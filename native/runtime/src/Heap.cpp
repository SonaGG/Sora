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
    if (!memory || !commit(memory, Nursery::kSize)) fail("cannot reserve the heap");
    base_ = memory;
    nursery_.initialize(memory);
    old_.initialize(memory + Nursery::kSize, kReservation - Nursery::kSize);
    remembered_.initialize();
    retained_.initialize();
    pending_.initialize();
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
    if (old_.usedBytes() + size > fullThreshold_) collect();
    oldMutex_.lock();
    auto* object = size < kLargeObjectSize ? reinterpret_cast<Object*>(old_.allocate(size)) : old_.allocateLarge(size);
    oldMutex_.unlock();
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
    if (object->clearBits(Object::kUnlogged) & Object::kUnlogged) remembered_.add(object);
}

void Heap::collect() {
    if (!world.stop()) return;
    collectStopped();
    world.resume();
}

void Heap::collectFully() {
    auto target = __atomic_load_n(&fullCollections_, __ATOMIC_RELAXED) + 1;
    while (__atomic_load_n(&fullCollections_, __ATOMIC_RELAXED) < target) {
        __atomic_store_n(&fullRequested_, true, __ATOMIC_RELAXED);
        collect();
    }
}

void Heap::visitRoots() {
    world.visitThreads([this](Thread& thread) {
        walkStack(stackMaps_, thread, visitRoot, this);
        if (thread.locals) thread.locals = forward(thread.locals);
        for (auto* scope = thread.roots; scope; scope = scope->previous) scope->visit(visitRoot, this);
    });
}

void Heap::collectStopped() {
    full_ = fullRequested_ || old_.usedBytes() > fullThreshold_ || (stress_ && youngCollections_ % 4 == 3);
    if (full_) {
        pins_.visit([this](Object* object) { old_.retain(object); });
        old_.beginFullCollection();
    }
    if (!stackMaps_.isLoaded()) stackMaps_.load(stackMapSection());
    visitRoots();
    references_.visitStrong([this](Object* object) { return forward(object); });
    if (full_) {
        scanStatics();
    } else {
        remembered_.visit([this](Object* object) { scan(object); });
    }
    trace();
    auto survives = [this](Object* object) { return survivor(object); };
    references_.updateWeak(survives);
    weakReferences_.update(survives, [this](WeakReference* reference) {
        if (isYoung(reference->target)) retain(reference);
    });
    cleaners_.update(survives, full_);
    cleaners_.startCollected();
    releasePins();
    remembered_.clear();
    world.visitThreads([](Thread& thread) { thread.resetBuffers(); });
    while (auto* object = retained_.pop()) remembered_.add(object);
    nursery_.clear(stress_);
    ++youngCollections_;
    if (!full_) return;
    fullRequested_ = false;
    old_.finishFullCollection();
    auto doubled = old_.usedBytes() * 2;
    fullThreshold_ = doubled > kMinimumFullThreshold ? doubled : kMinimumFullThreshold;
    ++fullCollections_;
}

void Heap::scanStatics() {
    if (!&sora_static_objects) return;
    for (uint32_t index = 0; index < sora_static_objects.count; ++index) {
        scan(reinterpret_cast<Object*>(static_cast<uintptr_t>(sora_static_objects.addresses[index])));
    }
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

void Heap::visitRoot(void* context, uintptr_t* slot) {
    *slot = reinterpret_cast<uintptr_t>(static_cast<Heap*>(context)->forward(reinterpret_cast<Object*>(*slot)));
}

void Heap::trace() {
    for (;;) {
        if (auto* object = old_.takeUnscanned()) scan(object);
        else if (auto* pending = pending_.pop()) scan(pending);
        else return;
    }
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
    if (isYoung(object) || (full_ && old_.isCondemned(object))) {
        if (object->isForwarded()) return object->forwardee();
        return object->state & Object::kMarked ? object : nullptr;
    }
    return !full_ || !old_.isLarge(object) || object->state & Object::kMarked ? object : nullptr;
}

void Heap::scan(Object* object) {
    sawPinned_ = false;
    object->visitReferences([this](CompressedReference& reference) {
        if (reference) reference = compress(forward(decompress<Object>(reference)));
    });
    if (object->typeInfo()->isWeak()) weakReferences_.add(object);
    if (isYoung(object)) return;
    object->state |= Object::kUnlogged;
    if (sawPinned_) retain(object);
}

void Heap::retain(Object* object) {
    object->state &= ~Object::kUnlogged;
    retained_.push(object);
}

Object* Heap::forward(Object* object) {
    if (isYoung(object)) return evacuate(object);
    if (!full_) return object;
    if (old_.isCondemned(object)) return evacuate(object);
    if (old_.isLarge(object) && !(object->state & Object::kMarked)) {
        object->state |= Object::kMarked;
        pending_.push(object);
    }
    return object;
}

Object* Heap::evacuate(Object* object) {
    if (object->isForwarded()) return object->forwardee();
    if (object->state & Object::kPinned && isYoung(object)) {
        sawPinned_ = true;
        if (!(object->state & Object::kMarked)) {
            object->state |= Object::kMarked;
            pending_.push(object);
        }
        return object;
    }
    size_t size = object->size();
    auto* copy = reinterpret_cast<Object*>(old_.allocate(size));
    __builtin_memcpy(copy, object, size);
    object->forwardTo(copy);
    return copy;
}

}
