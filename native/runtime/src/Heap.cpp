#include "Heap.h"

#include "Platform.h"
#include "RootScope.h"
#include "StackWalker.h"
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
    pendingLarge_.initialize();
    fullThreshold_ = kMinimumFullThreshold;
    stackMaps_.load(stackMapSection());
    resetNursery();
}

void Heap::setStress(bool enabled) {
    stress_ = enabled;
    if (enabled) sora_thread.limit = sora_thread.top;
}

void Heap::resetNursery() {
    if (stress_) __builtin_memset(nursery_, kPoison, static_cast<size_t>(cursor_ - nursery_));
    cursor_ = nursery_;
    sora_thread.top = sora_thread.limit = nursery_;
}

Object* Heap::allocate(TypeInfo* type, uint32_t elementCount) {
    size_t size = type->instanceSize + static_cast<size_t>(type->elementSize) * elementCount;
    size = (size + kObjectAlignment - 1) & ~(kObjectAlignment - 1);
    if (stress_) collect();
    Object* object;
    if (size >= kLargeObjectSize) {
        if (old_.usedBytes() + size > fullThreshold_) collect();
        object = old_.allocateLarge(size);
        object->state = Object::kUnlogged;
        remember(object);
    } else {
        object = reinterpret_cast<Object*>(allocateYoung(size));
    }
    object->setTypeInfo(type);
    if (type->elementSize) object->elementCount() = elementCount;
    return object;
}

uint8_t* Heap::allocateYoung(size_t size) {
    auto& thread = sora_thread;
    if (size > static_cast<size_t>(cursor_ - thread.top)) {
        size_t missing = size - static_cast<size_t>(cursor_ - thread.top);
        size_t growth = missing > kLocalBufferSize ? missing : kLocalBufferSize;
        auto* end = nursery_ + kNurserySize;
        if (growth > static_cast<size_t>(end - cursor_)) growth = missing;
        if (growth > static_cast<size_t>(end - cursor_)) {
            collect();
            return allocateYoung(size);
        }
        __builtin_memset(cursor_, 0, growth);
        cursor_ += growth;
    }
    auto* result = thread.top;
    thread.top += size;
    thread.limit = stress_ ? thread.top : cursor_;
    return result;
}

void Heap::remember(Object* object) {
    object->state &= ~Object::kUnlogged;
    remembered_.push(object);
}

void Heap::collect() {
    full_ = old_.usedBytes() > fullThreshold_ || (stress_ && youngCollections_ % 4 == 3);
    if (full_) old_.beginFullCollection();
    walkStack(stackMaps_, visitRoot, this);
    for (auto* scope = sora_thread.roots; scope; scope = scope->previous) scope->visit(visitRoot, this);
    if (!full_) {
        for (size_t index = 0; index < remembered_.size(); ++index) {
            auto* object = remembered_[index];
            object->state |= Object::kUnlogged;
            scan(object);
        }
    }
    trace();
    remembered_.clear();
    resetNursery();
    ++youngCollections_;
    if (!full_) return;
    old_.finishFullCollection();
    auto doubled = old_.usedBytes() * 2;
    fullThreshold_ = doubled > kMinimumFullThreshold ? doubled : kMinimumFullThreshold;
    ++fullCollections_;
}

void Heap::visitRoot(void* context, uintptr_t* slot) {
    *slot = reinterpret_cast<uintptr_t>(static_cast<Heap*>(context)->forward(reinterpret_cast<Object*>(*slot)));
}

void Heap::trace() {
    for (;;) {
        if (auto* object = old_.takeUnscanned()) scan(object);
        else if (auto* large = pendingLarge_.pop()) scan(large);
        else return;
    }
}

void Heap::scan(Object* object) {
    object->visitReferences([this](CompressedReference& reference) {
        if (reference) reference = compress(forward(decompress<Object>(reference)));
    });
}

Object* Heap::forward(Object* object) {
    if (isYoung(object)) return evacuate(object);
    if (!full_) return object;
    if (old_.isCondemned(object)) return evacuate(object);
    if (old_.isLarge(object) && !(object->state & Object::kMarked)) {
        object->state |= Object::kMarked | Object::kUnlogged;
        pendingLarge_.push(object);
    }
    return object;
}

Object* Heap::evacuate(Object* object) {
    if (object->isForwarded()) return object->forwardee();
    size_t size = object->size();
    auto* copy = reinterpret_cast<Object*>(old_.allocate(size));
    __builtin_memcpy(copy, object, size);
    copy->state |= Object::kUnlogged;
    object->forwardTo(copy);
    return copy;
}

}
