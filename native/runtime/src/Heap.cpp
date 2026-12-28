#include "Heap.h"

#include "Platform.h"
#include "RootScope.h"
#include "StackWalker.h"
#include "StaticObjects.h"
#include "Thread.h"
#include "World.h"

namespace sora {

Heap heap;

void Heap::initialize() {
    if (imageEnd() > kImageLimit) fail("the executable is loaded above 4 GB");
    auto* memory = static_cast<uint8_t*>(reserveLow(kReservation, kAddressLimit));
    if (!memory) fail("cannot reserve the heap");
    base_ = memory;
    nursery_.initialize(memory);
    old_.initialize(memory + Nursery::kReservation, kReservation - Nursery::kReservation);
    remembered_.initialize();
    retained_.initialize();
    tracing_.initialize();
    marker_.initialize(old_);
    markedWeak_.initialize();
    pins_.initialize();
    references_.initialize();
    fullThreshold_ = kMinimumFullThreshold;
}

void Heap::setStress(bool enabled) {
    stress_ = enabled;
    if (enabled) sora_thread.limit = sora_thread.bufferEnd = sora_thread.top;
}

Object* Heap::allocate(TypeInfo* type, uint32_t elementCount) {
    size_t size = type->instanceSize + static_cast<size_t>(type->elementSize) * elementCount;
    size = (size + kObjectAlignment - 1) & ~(kObjectAlignment - 1);
    if (stress_) collect();
    auto* object = size < kLargeObjectSize ? reinterpret_cast<Object*>(allocateYoung(size)) : nullptr;
    if (!object) object = allocateOld(size);
    object->setTypeInfo(type);
    if (type->elementSize) object->elementCount() = elementCount;
    return object;
}

Object* Heap::allocateOld(size_t size) {
    if (old_.usedBytes() + size > limit()) collect();
    auto* object = size < kLargeObjectSize ? reinterpret_cast<Object*>(old_.allocate(size)) : old_.allocateLarge(size);
    remembered_.add(object);
    return object;
}

uint8_t* Heap::allocateYoung(size_t size) {
    auto& thread = sora_thread;
    for (int attempt = 0; size > static_cast<size_t>(thread.bufferEnd - thread.top);) {
        if (__atomic_load_n(&sora_stop_requested, __ATOMIC_RELAXED)) world.poll();
        else if (nursery_.refill(size)) break;
        else if (++attempt == kAttempts) return nullptr;
        else collect();
    }
    auto* result = thread.top;
    thread.top += size;
    if (stress_) thread.bufferEnd = thread.top;
    thread.limit = thread.bufferEnd;
    return result;
}

Object* Heap::pin(Object* object) {
    if (!contains(object)) return object;
    pinMutex_.lock();
    if (isYoung(object) && !(object->state & Object::kPinned)) {
        if (pinnedNurseryBytes_ + object->size() > kPinnedNurseryLimit) {
            pinMutex_.unlock();
            RootScope scope(&object, 1);
            collect();
            return pin(object);
        }
        pinnedNurseryBytes_ += object->size();
    }
    pins_.add(object);
    pinMutex_.unlock();
    return object;
}

void Heap::unpin(Object* object) {
    if (!contains(object)) return;
    MutexGuard guard(pinMutex_);
    pins_.remove(object);
    if (isYoung(object) && !(object->state & Object::kPinned)) pinnedNurseryBytes_ -= object->size();
}

void Heap::remember(Object* object) {
    if (sora_marking && old_.isMarkable(object)) marker_.addReferences(object);
    if (object->clearBits(Object::kUnlogged) & Object::kUnlogged) remembered_.add(object);
}

void Heap::collect() {
    if (!world.stop()) return;
    collectStopped();
    world.resume();
}

void Heap::collectFully() {
    auto target = __atomic_load_n(&compactions_, __ATOMIC_RELAXED) + 1;
    while (__atomic_load_n(&compactions_, __ATOMIC_RELAXED) < target) {
        __atomic_store_n(&fullRequested_, true, __ATOMIC_RELAXED);
        collect();
    }
}

template <typename Visit>
void Heap::visitStatics(Visit visit) {
    if (!&sora_static_objects) return;
    for (uint32_t index = 0; index < sora_static_objects.count; ++index) {
        visit(reinterpret_cast<Object*>(static_cast<uintptr_t>(sora_static_objects.addresses[index])));
    }
}

void Heap::visitRoots() {
    auto& tracer = tracing_.leader();
    world.visitThreads([&](Thread& thread) {
        walkStack(stackMaps_, thread, Tracer::visitRoot, &tracer);
        if (thread.locals) thread.locals = tracer.forward(thread.locals);
        for (auto* scope = thread.roots; scope; scope = scope->previous) scope->visit(Tracer::visitRoot, &tracer);
    });
    references_.visitStrong([&](Object* object) { return tracer.forward(object); });
    if (full_) visitStatics([&](Object* object) { tracer.scan(object); });
    else visitRemembered();
}

void Heap::visitRemembered() {
    if (remembered_.size() >= kSharedListSize) tracing_.shareList(remembered_.entries(), remembered_.size());
    else remembered_.visit([this](Object* object) { tracing_.leader().scan(object); });
}

bool Heap::shouldCompact() const {
    if (fullRequested_ || (stress_ && youngCollections_ % 8 == 7)) return true;
    size_t used = old_.usedBytes();
    return used > limit() && (marker_.isActive() || used < kConcurrentMinimum);
}

void Heap::collectStopped() {
    full_ = shouldCompact();
    if (full_) prepareFull();
    if (!stackMaps_.isLoaded()) stackMaps_.load(stackMapSection());
    tracing_.begin();
    if (full_) pins_.visit([this](Object* object) { if (!isYoung(object)) tracing_.leader().forward(object); });
    visitRoots();
    tracing_.run();
    examine();
    collectNursery();
    ++youngCollections_;
    if (full_) finishFull();
    else advanceMarking();
}

void Heap::examine() {
    references_.updateWeak([this](Object* object) { return survivor(object); });
    for (auto* step : afterMarking_) {
        if (step) step(*this);
    }
}

void Heap::prepareFull() {
    if (marker_.isActive()) {
        marker_.cancel();
        old_.cancelMarking();
        markedWeak_.clear();
    }
    pins_.visit([this](Object* object) { old_.retain(object); });
    old_.beginFullCollection();
    tracing_.abandonChunks();
}

void Heap::finishFull() {
    fullRequested_ = false;
    old_.finishFullCollection();
    resetThreshold();
    ++fullCollections_;
    __atomic_fetch_add(&compactions_, 1, __ATOMIC_RELAXED);
}

void Heap::resetThreshold() {
    auto doubled = old_.usedBytes() * 2;
    fullThreshold_ = doubled > kMinimumFullThreshold ? doubled : kMinimumFullThreshold;
}

void Heap::collectNursery() {
    releasePins();
    remembered_.clear();
    size_t allocating = 0;
    world.visitThreads([&](Thread& thread) {
        allocating += thread.bufferEnd != nullptr;
        thread.resetBuffers();
    });
    while (auto* object = retained_.pop()) remembered_.add(object);
    if (stress_) nursery_.poison();
    if (allocating) nursery_.resize(allocating);
    nursery_.clear();
    old_.trimPool();
}

void Heap::advanceMarking() {
    if (marker_.isActive()) {
        if (marker_.finish()) finishMarking();
    } else if (old_.usedBytes() > fullThreshold_ || (stress_ && youngCollections_ % 8 == 1)) {
        startMarking();
    }
}

void Heap::startMarking() {
    old_.beginMarking();
    tracing_.abandonChunks();
    marker_.begin();
    world.visitThreads([this](Thread& thread) {
        walkStack(stackMaps_, thread, Marker::visitRoot, &marker_);
        marker_.add(thread.locals);
        for (auto* scope = thread.roots; scope; scope = scope->previous) scope->visit(Marker::visitRoot, &marker_);
    });
    references_.visitStrong([this](Object* object) {
        marker_.add(object);
        return object;
    });
    visitStatics([this](Object* object) { marker_.addReferences(object); });
    remembered_.visit([this](Object* object) { marker_.addReferences(object); });
    pins_.visit([this](Object* object) {
        if (isYoung(object)) marker_.addReferences(object);
        else marker_.add(object);
    });
    marker_.start();
}

void Heap::finishMarking() {
    sweeping_ = true;
    while (auto* object = markedWeak_.pop()) weakReferences_.add(object);
    examine();
    sweeping_ = false;
    remembered_.retain([this](Object* object) { return old_.isLive(object); });
    old_.finishMarking();
    resetThreshold();
    ++fullCollections_;
    if (old_.reservedBytes() > old_.usedBytes() * 4 + kMinimumFullThreshold) fullRequested_ = true;
}

uint32_t Heap::identityHash(Object* object) {
    if (!object) return 0;
    if (!contains(object)) return static_cast<uint32_t>(reinterpret_cast<uintptr_t>(object) >> kReferenceShift) * 0x9E3779B1u;
    uint32_t state = __atomic_load_n(&object->state, __ATOMIC_RELAXED);
    while (!(state >> Object::kHashShift)) {
        auto seed = __atomic_add_fetch(&hashSeed_, 0x9E3779B9u, __ATOMIC_RELAXED);
        auto hash = (seed ^ seed >> 15) * 0x85EBCA6Bu >> Object::kHashShift;
        auto hashed = state | hash << Object::kHashShift;
        if (__atomic_compare_exchange_n(&object->state, &state, hashed, false, __ATOMIC_RELAXED, __ATOMIC_RELAXED)) state = hashed;
    }
    return state >> Object::kHashShift;
}

void Heap::releasePins() {
    pinnedNurseryBytes_ = 0;
    nursery_.clearHoles();
    pins_.retain([this](Object* object) {
        if (!isYoung(object)) return true;
        if (!(object->state & Object::kMarked)) return false;
        object->state &= ~Object::kMarked;
        auto size = object->size();
        pinnedNurseryBytes_ += size;
        auto* begin = reinterpret_cast<uint8_t*>(object);
        nursery_.addHole(begin, begin + size);
        return true;
    });
}

Object* Heap::survivor(Object* object) {
    if (!contains(object)) return object;
    if (sweeping_) return isYoung(object) || old_.isLive(object) ? object : nullptr;
    if (isYoung(object) || (full_ && old_.isCondemned(object))) {
        if (object->isForwarded()) return object->forwardee();
        return object->state & Object::kMarked ? object : nullptr;
    }
    return !full_ || !old_.staysInPlace(object) || old_.marks().isMarked(object) ? object : nullptr;
}

void Heap::retain(Object* object) {
    MutexGuard guard(retainedMutex_);
    object->state &= ~Object::kUnlogged;
    retained_.push(object);
}

}
