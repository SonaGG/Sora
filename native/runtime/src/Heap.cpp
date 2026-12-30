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
    if constexpr (kReferenceBase == 0) {
        if (imageEnd() > kImageLimit) fail("the executable is loaded above 4 GB");
    }
    uint8_t* memory = nullptr;
    for (reservation_ = kReservation; reservation_ >= kMinimumReservation; reservation_ /= 2) {
        memory = static_cast<uint8_t*>(reserveLow(reservation_, kAddressLimit));
        if (memory) break;
    }
    if (!memory) fail("cannot reserve the heap");
    base_ = memory;
    nursery_.initialize(memory);
    old_.initialize(memory + Nursery::kReservation, reservation_ - Nursery::kReservation);
    remembered_.initialize();
    dirty_.initialize(old_);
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
    stressInterval_ = kMinimumStressInterval;
    if (enabled) sora_thread.limit = sora_thread.bufferEnd = sora_thread.top;
}

Object* Heap::allocate(TypeInfo* type, uint32_t elementCount) {
    size_t size = type->instanceSize + static_cast<size_t>(type->elementSize) * elementCount;
    size = (size + kObjectAlignment - 1) & ~(kObjectAlignment - 1);
    if (stress_) collect();
    auto* object = size < kLargeObjectSize ? reinterpret_cast<Object*>(allocateYoung(size)) : allocateLarge(size);
    if (!object) object = allocateOld(size);
    object->setTypeInfo(type);
    if (type->elementSize) object->elementCount() = elementCount;
    return object;
}

Object* Heap::allocateOld(size_t size) {
    if (old_.usedBytes() + size > limit()) collect();
    auto* object = reinterpret_cast<Object*>(old_.allocate(size));
    __builtin_memset(object, 0, size);
    remembered_.add(object);
    youngLog_.addAllocated(size);
    return object;
}

Object* Heap::allocateLarge(size_t size) {
    size_t young = old_.youngLargeBytes();
    if ((young && young + ChunkSpace::bytesOfLarge(size) > kYoungLargeLimit) || old_.usedBytes() + size > limit()) collect();
    youngLog_.addAllocated(size);
    return old_.allocateLarge(size);
}

uint8_t* Heap::allocateYoung(size_t size) {
    auto& thread = sora_thread;
    for (int attempt = 0; size > static_cast<size_t>(thread.bufferEnd - thread.top);) {
        if (__atomic_load_n(&sora_stop_requested, __ATOMIC_RELAXED)) world.poll();
        else if (!isCrowded() && nursery_.refill(size)) break;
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

void Heap::remember(Object* array, const CompressedReference* begin, size_t count) {
    if (!count) return;
    auto isSliced = old_.isLarge(array) && dirty_.add(array, begin, begin + count, [this, array](auto* first, auto* last) {
        if (sora_marking) marker_.addReferences(array, first, last);
    });
    if (!isSliced) remember(array);
}

void Heap::collect() {
    Pause pause;
    pause.requestTime = monotonicNanoseconds();
    if (!world.stop()) return;
    pause.startTime = monotonicNanoseconds();
    collectStopped();
    pause.endTime = monotonicNanoseconds();
    log_.add(pause);
    if (!full_) youngLog_.add(pause);
    world.resume();
}

void Heap::collectFully() {
    auto target = __atomic_load_n(&compactions_, __ATOMIC_RELAXED) + 1;
    while (__atomic_load_n(&compactions_, __ATOMIC_RELAXED) < target) {
        __atomic_store_n(&fullRequested_, true, __ATOMIC_RELAXED);
        collect();
    }
}

void Heap::requestMarking() {
    scheduleMarking();
    collect();
}

void Heap::visitRoots() {
    auto& tracer = tracing_.leader();
    auto& record = log_.current();
    auto visitedBefore = tracer.visitedRoots();
    world.visitThreads([&](Thread& thread) {
        walkStack(stackMaps_, thread, Tracer::visitRoot, &tracer);
        if (thread.locals) thread.locals = tracer.forward(thread.locals);
        record.threadLocals += full_ && thread.locals;
        for (auto* scope = thread.roots; scope; scope = scope->previous) scope->visit(Tracer::visitRoot, &tracer);
    });
    auto visit = [&](Object* object) {
        record.retainedReferences += full_;
        return tracer.forward(object);
    };
    if (full_) references_.visitStrong(visit);
    else references_.visitFreshStrong(visit);
    dirty_.take([&](Object* array, CompressedReference* begin, CompressedReference* end) {
        if (!full_) tracer.scan(array, begin, end);
    });
    if (!full_) return visitRemembered();
    record.stackReferences = static_cast<int64_t>(tracer.visitedRoots() - visitedBefore);
    visitStaticObjects([&](Object* object) {
        tracer.scan(object);
        ++record.staticObjects;
    });
}

void Heap::visitRemembered() {
    if (remembered_.size() >= kSharedListSize) tracing_.shareList(remembered_.entries(), remembered_.size());
    else remembered_.visit([this](Object* object) { tracing_.leader().scan(object); });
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
    if (!full_ && old_.isYoungLarge(object)) return object->state & Object::kMarked ? object : nullptr;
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
