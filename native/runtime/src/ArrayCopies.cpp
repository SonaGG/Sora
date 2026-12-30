#include "Array.h"
#include "Exceptions.h"
#include "Heap.h"
#include "RootScope.h"

namespace {

void beforeStore(sora::Array* target, size_t from, size_t count) {
    auto* info = target->typeInfo();
    if (!info->hasElementReferences() || !(target->state & sora::Object::kUnlogged)) return;
    size_t slots = info->elementSlots();
    sora::heap.remember(target, target->elementReferences() + from * slots, count * slots);
}

void copy(sora::Array* source, size_t from, sora::Array* target, size_t to, size_t count) {
    beforeStore(target, to, count);
    size_t size = target->typeInfo()->elementSize;
    __builtin_memmove(target->bytes() + to * size, source->bytes() + from * size, count * size);
}

}

extern "C" {

void sora_copy_elements(sora::Array* source, sora::Array* target, uint32_t position) { copy(source, 0, target, position, source->count); }

sora::Array* sora_copy_array(sora::Array* source) {
    sora::Object* roots[] = {source};
    sora::RootScope scope(roots, 1);
    auto* copied = sora::Array::create(*source->typeInfo(), source->count);
    copy(static_cast<sora::Array*>(roots[0]), 0, copied, 0, copied->count);
    return copied;
}

void sora_copy_flat_elements(sora::Array* source, uint32_t from, sora::Array* target, uint32_t to, uint32_t count) {
    if (static_cast<uint64_t>(from) + count > source->count || static_cast<uint64_t>(to) + count > target->count) {
        sora_throw_array_index_out_of_bounds_exception();
    }
    if (source->type != target->type) sora_throw_illegal_argument_exception();
    copy(source, from, target, to, count);
}

void sora_clear_flat_elements(sora::Array* array, uint32_t from, uint32_t count) {
    if (static_cast<uint64_t>(from) + count > array->count) sora_throw_array_index_out_of_bounds_exception();
    beforeStore(array, from, count);
    size_t size = array->typeInfo()->elementSize;
    __builtin_memset(array->bytes() + from * size, 0, count * size);
}

}
