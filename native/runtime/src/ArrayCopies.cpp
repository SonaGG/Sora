#include "Array.h"
#include "Heap.h"
#include "RootScope.h"

extern "C" {

void sora_copy_elements(sora::Array* source, sora::Array* target, uint32_t position);

sora::Array* sora_copy_array(sora::Array* source) {
    sora::Object* roots[] = {source};
    sora::RootScope scope(roots, 1);
    auto* copy = sora::Array::create(*source->typeInfo(), source->count);
    source = static_cast<sora::Array*>(roots[0]);
    sora_copy_elements(source, copy, 0);
    return copy;
}

void sora_copy_elements(sora::Array* source, sora::Array* target, uint32_t position) {
    if (target->typeInfo()->elementsAreReferences() && (target->state & sora::Object::kUnlogged)) {
        sora::heap.remember(target, target->elements<sora::CompressedReference>() + position, source->count);
    }
    size_t size = source->typeInfo()->elementSize;
    __builtin_memmove(target->bytes() + position * size, source->bytes(), source->count * size);
}

}
