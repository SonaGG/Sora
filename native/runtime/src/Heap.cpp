#include "Heap.h"

#include "Platform.h"
#include "RootScope.h"
#include "StackWalker.h"
#include "StaticObjects.h"
#include "Thread.h"

namespace sora {

Heap heap;

void Heap::initialize() {
    if (imageEnd() > kImageLimit) fail("the executable is loaded above 4 GB");
    auto* memory = static_cast<uint8_t*>(reserveLow(kReservation, kAddressLimit));
    if (!memory || !commit(memory, kNurserySize)) fail("cannot reserve the heap");
    nursery_ = memory;
    old_.initialize(memory + kNurserySize, kReservation - kNurserySize);
    remembered_.initialize();
    retained_.initialize();
    pending_.initialize();
    pins_.initialize();
    holes_.initialize();
    references_.initialize();
    fullThreshold_ = kMinimumFullThreshold;
    resetNursery();
}

void Heap::setStress(bool enabled) {
    stress_ = enabled;
    if (enabled) sora_thread.limit = sora_thread.top;
}

void Heap::resetNursery() {
    if (stress_) poisonRegion();
    selectRegion(nursery_);
}

void Heap::selectRegion(uint8_t* start) {
    region_ = start;
    for (auto isMoved = true; isMoved;) {
        isMoved = false;
        regionEnd_ = nursery_ + kNurserySize;
        for (size_t index = 0; index < holes_.size(); ++index) {
            auto hole = holes_[index];
            if (hole.begin < region_) continue;
            if (hole.begin == region_) {
                region_ = hole.end;
                isMoved = true;
            } else if (hole.begin < regionEnd_) {
                regionEnd_ = hole.begin;
            }
        }
    }
    cursor_ = region_;
    sora_thread.top = sora_thread.limit = region_;
}

bool Heap::skipHole() {
    if (regionEnd_ == nursery_ + kNurserySize) return false;
    selectRegion(regionEnd_);
    return true;
}

void Heap::poisonRegion() {
    auto* end = cursor_;
    selectRegion(nursery_);
    while (region_ < end) {
        auto* limit = regionEnd_ < end ? regionEnd_ : end;
        __builtin_memset(region_, kPoison, static_cast<size_t>(limit - region_));
        if (!skipHole()) return;
    }
}

Object* Heap::allocate(TypeInfo* type, uint32_t elementCount) {
    size_t size = type->instanceSize + static_cast<size_t>(type->elementSize) * elementCount;
    size = (size + kObjectAlignment - 1) & ~(kObjectAlignment - 1);
    if (stress_) collect();
    auto* object = size < kLargeObjectSize ? reinterpret_cast<Object*>(allocateYoung(size, false)) : nullptr;
    if (!object) object = allocateOld(size);
    object->setTypeInfo(type);
    if (type->elementSize) object->elementCount() = elementCount;
    return object;
}

Object* Heap::allocateOld(size_t size) {
    if (old_.usedBytes() + size > fullThreshold_) collect();
    auto* object = size < kLargeObjectSize ? reinterpret_cast<Object*>(old_.allocate(size)) : old_.allocateLarge(size);
    object->state = Object::kUnlogged;
    remember(object);
    return object;
}

uint8_t* Heap::allocateYoung(size_t size, bool isFresh) {
    auto& thread = sora_thread;
    if (size > static_cast<size_t>(cursor_ - thread.top)) {
        size_t missing = size - static_cast<size_t>(cursor_ - thread.top);
        size_t growth = missing > kLocalBufferSize ? missing : kLocalBufferSize;
        if (growth > static_cast<size_t>(regionEnd_ - cursor_)) growth = missing;
        if (growth > static_cast<size_t>(regionEnd_ - cursor_)) {
            if (skipHole()) return allocateYoung(size, isFresh);
            if (isFresh) return nullptr;
            collect();
            return allocateYoung(size, true);
        }
        __builtin_memset(cursor_, 0, growth);
        cursor_ += growth;
    }
    auto* result = thread.top;
    thread.top += size;
    thread.limit = stress_ ? thread.top : cursor_;
    return result;
}

Object* Heap::pin(Object* object) {
    if (!contains(object)) return object;
    if (isYoung(object) && !(object->state & Object::kPinned)) {
        if (pinnedNurseryBytes_ + object->size() > kPinnedNurseryLimit) {
            RootScope scope(&object, 1);
            collect();
        } else {
            pinnedNurseryBytes_ += object->size();
        }
    }
    pins_.add(object);
    return object;
}

void Heap::unpin(Object* object) {
    if (!contains(object)) return;
    pins_.remove(object);
    if (isYoung(object) && !(object->state & Object::kPinned)) pinnedNurseryBytes_ -= object->size();
}

void Heap::remember(Object* object) {
    object->state &= ~Object::kUnlogged;
    remembered_.push(object);
}

void Heap::collect() {
    full_ = old_.usedBytes() > fullThreshold_ || (stress_ && youngCollections_ % 4 == 3);
    if (full_) {
        pins_.visit([this](Object* object) { old_.retain(object); });
        old_.beginFullCollection();
    }
    if (!stackMaps_.isLoaded()) stackMaps_.load(stackMapSection());
    walkStack(stackMaps_, visitRoot, this);
    for (auto* scope = sora_thread.roots; scope; scope = scope->previous) scope->visit(visitRoot, this);
    references_.visitStrong([this](Object* object) { return forward(object); });
    if (full_) {
        scanStatics();
    } else {
        for (size_t index = 0; index < remembered_.size(); ++index) scan(remembered_[index]);
    }
    trace();
    references_.updateWeak([this](Object* object) { return survivor(object); });
    releasePins();
    remembered_.clear();
    auto remembered = remembered_;
    remembered_ = retained_;
    retained_ = remembered;
    resetNursery();
    ++youngCollections_;
    if (!full_) return;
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
    uint32_t hash = object->state >> Object::kHashShift;
    while (!hash) {
        hashSeed_ += 0x9E3779B9u;
        hash = ((hashSeed_ ^ hashSeed_ >> 15) * 0x85EBCA6Bu) >> Object::kHashShift;
        object->state |= hash << Object::kHashShift;
    }
    return hash;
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
    holes_.clear();
    pins_.retain([this](Object* object) {
        if (!isYoung(object)) return true;
        if (!(object->state & Object::kMarked)) return false;
        object->state &= ~Object::kMarked;
        auto size = object->size();
        pinnedNurseryBytes_ += size;
        auto* begin = reinterpret_cast<uint8_t*>(object);
        holes_.push({begin, begin + size});
        return true;
    });
}

Object* Heap::survivor(Object* object) {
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
    if (isYoung(object)) return;
    if (sawPinned_) {
        object->state &= ~Object::kUnlogged;
        retained_.push(object);
    } else {
        object->state |= Object::kUnlogged;
    }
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
