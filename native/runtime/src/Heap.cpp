#include "Heap.h"

#include "StackWalker.h"

namespace flint {

constinit Heap heap;

void Heap::initialize(size_t spaceSize) {
    if (imageEnd() > kAddressLimit) fail("the executable is loaded outside the compressed address range");
    auto* memory = static_cast<uint8_t*>(reserveLow(spaceSize * 2, kAddressLimit));
    if (!memory || !commit(memory, spaceSize)) fail("cannot reserve the heap");
    current_ = memory;
    reserve_ = memory + spaceSize;
    top_ = current_;
    limit_ = current_ + spaceSize;
    spaceSize_ = spaceSize;
    stackMaps_.load(stackMapSection());
}

Object* Heap::allocate(TypeInfo* type, uint32_t elementCount) {
    size_t size = type->instanceSize + static_cast<size_t>(type->elementSize) * elementCount;
    size = (size + kObjectAlignment - 1) & ~(kObjectAlignment - 1);
    if (stress_ || size > static_cast<size_t>(limit_ - top_)) {
        collect();
        if (size > static_cast<size_t>(limit_ - top_)) fail("out of memory");
    }
    auto* object = reinterpret_cast<Object*>(top_);
    top_ += size;
    object->type = compress(type);
    if (type->elementSize) object->elementCount() = elementCount;
    return object;
}

void Heap::collect() {
    if (!commit(reserve_, spaceSize_)) fail("cannot commit memory for a collection");
    auto* from = current_;
    auto* target = reserve_;
    top_ = target;
    limit_ = target + spaceSize_;
    walkStack(stackMaps_, visitRoot, this);
    scan(target);
    current_ = target;
    reserve_ = from;
    decommit(from, spaceSize_);
    ++collections_;
}

void Heap::visitRoot(void* context, uintptr_t* slot) {
    auto* self = static_cast<Heap*>(context);
    auto* object = reinterpret_cast<Object*>(*slot);
    if (self->contains(object)) *slot = reinterpret_cast<uintptr_t>(self->evacuate(object));
}

Object* Heap::evacuate(Object* object) {
    if (object->isForwarded()) return object->forwardee();
    size_t size = object->size();
    auto* copy = reinterpret_cast<Object*>(top_);
    top_ += size;
    __builtin_memcpy(copy, object, size);
    object->forwardTo(copy);
    return copy;
}

void Heap::scan(uint8_t* cursor) {
    while (cursor < top_) {
        auto* object = reinterpret_cast<Object*>(cursor);
        object->visitReferences([this](CompressedReference& reference) {
            auto* target = decompress<Object>(reference);
            if (contains(target)) reference = compress(evacuate(target));
        });
        cursor += object->size();
    }
}

}
