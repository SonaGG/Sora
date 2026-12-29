#include "Alias.h"
#include "Array.h"
#include "Exceptions.h"
#include "Heap.h"
#include "Vector.h"

namespace sora {

namespace {

void beforeStore(Array* array, uint32_t index, uint32_t count) {
    if (array->state & Object::kUnlogged) heap.remember(array, array->elements<CompressedReference>() + index, count);
}

[[gnu::always_inline]] inline bool isInside(const Array* array, int32_t index, int32_t count) {
    return (index | count) >= 0 && static_cast<uint32_t>(index) + static_cast<uint32_t>(count) <= array->count;
}

template <typename T>
[[gnu::always_inline]] inline uint8_t* storeRest(uint8_t* target, uint64_t pattern, size_t size) {
    if (!(size & sizeof(T))) return target;
    store(target, static_cast<T>(pattern));
    return target + sizeof(T);
}

void fill(Array* array, int32_t from, int32_t to, uint64_t pattern, size_t elementSize) {
    if (from < 0 || to > static_cast<int32_t>(array->count)) sora_throw_index_out_of_bounds_exception();
    if (from > to) sora_throw_illegal_argument_exception();
    auto* target = array->bytes() + static_cast<size_t>(from) * elementSize;
    auto size = static_cast<size_t>(to - from) * elementSize;
    auto vector = Words{pattern, pattern};
    for (; size >= sizeof(vector); size -= sizeof(vector), target += sizeof(vector)) store(target, vector);
    target = storeRest<uint64_t>(target, pattern, size);
    target = storeRest<uint32_t>(target, pattern, size);
    target = storeRest<uint16_t>(target, pattern, size);
    storeRest<uint8_t>(target, pattern, size);
}

template <typename U>
constexpr uint64_t kRepeat = UINT64_MAX / static_cast<U>(~U{0});

template <typename U, typename T>
[[gnu::always_inline]] inline void fillWith(Array* array, int32_t from, int32_t to, T value) {
    fill(array, from, to, __builtin_bit_cast(U, value) * kRepeat<U>, sizeof(T));
}

template <typename T>
uint8_t* checkedAddress(Array* array, int32_t index) {
    if (static_cast<uint64_t>(static_cast<uint32_t>(index)) + sizeof(T) > array->count) sora_throw_array_index_out_of_bounds_exception();
    return array->elements<uint8_t>() + index;
}

}

void Array::store(uint32_t index, Object* value) {
    beforeStore(this, index, 1);
    elements<CompressedReference>()[index] = compress(value);
}

}

extern "C" {

void Kotlin_ByteArray_copyImpl(sora::Array* source, int32_t from, sora::Array* target, int32_t to, int32_t count) {
    auto size = static_cast<uint32_t>(count);
    if (!sora::isInside(source, from, count) || !sora::isInside(target, to, count)) sora_throw_array_index_out_of_bounds_exception();
    size_t elementSize = source->typeInfo()->elementSize;
    __builtin_memmove(target->bytes() + static_cast<uint32_t>(to) * elementSize, source->bytes() + static_cast<uint32_t>(from) * elementSize,
                      size * elementSize);
}

SORA_ALIAS(void, Kotlin_BooleanArray_copyImpl, (sora::Array* source, int32_t from, sora::Array* target, int32_t to, int32_t count), Kotlin_ByteArray_copyImpl);
SORA_ALIAS(void, Kotlin_CharArray_copyImpl, (sora::Array* source, int32_t from, sora::Array* target, int32_t to, int32_t count), Kotlin_ByteArray_copyImpl);
SORA_ALIAS(void, Kotlin_ShortArray_copyImpl, (sora::Array* source, int32_t from, sora::Array* target, int32_t to, int32_t count), Kotlin_ByteArray_copyImpl);
SORA_ALIAS(void, Kotlin_IntArray_copyImpl, (sora::Array* source, int32_t from, sora::Array* target, int32_t to, int32_t count), Kotlin_ByteArray_copyImpl);
SORA_ALIAS(void, Kotlin_LongArray_copyImpl, (sora::Array* source, int32_t from, sora::Array* target, int32_t to, int32_t count), Kotlin_ByteArray_copyImpl);
SORA_ALIAS(void, Kotlin_FloatArray_copyImpl, (sora::Array* source, int32_t from, sora::Array* target, int32_t to, int32_t count), Kotlin_ByteArray_copyImpl);
SORA_ALIAS(void, Kotlin_DoubleArray_copyImpl, (sora::Array* source, int32_t from, sora::Array* target, int32_t to, int32_t count), Kotlin_ByteArray_copyImpl);

void Kotlin_Array_copyImpl(sora::Array* source, int32_t from, sora::Array* target, int32_t to, int32_t count) {
    if (sora::isInside(target, to, count)) sora::beforeStore(target, static_cast<uint32_t>(to), static_cast<uint32_t>(count));
    Kotlin_ByteArray_copyImpl(source, from, target, to, count);
}

void Kotlin_Array_fillImpl(sora::Array* array, int32_t from, int32_t to, sora::Object* value) {
    if (from <= to && sora::isInside(array, from, to - from)) {
        sora::beforeStore(array, static_cast<uint32_t>(from), static_cast<uint32_t>(to - from));
    }
    sora::fillWith<uint32_t>(array, from, to, sora::compress(value));
}

void Kotlin_BooleanArray_fillImpl(sora::Array* array, int32_t from, int32_t to, bool value) {
    sora::fillWith<uint8_t>(array, from, to, value);
}

void Kotlin_ByteArray_fillImpl(sora::Array* array, int32_t from, int32_t to, int8_t value) {
    sora::fillWith<uint8_t>(array, from, to, value);
}

void Kotlin_CharArray_fillImpl(sora::Array* array, int32_t from, int32_t to, char16_t value) {
    sora::fillWith<uint16_t>(array, from, to, value);
}

void Kotlin_ShortArray_fillImpl(sora::Array* array, int32_t from, int32_t to, int16_t value) {
    sora::fillWith<uint16_t>(array, from, to, value);
}

void Kotlin_IntArray_fillImpl(sora::Array* array, int32_t from, int32_t to, int32_t value) {
    sora::fillWith<uint32_t>(array, from, to, value);
}

void Kotlin_LongArray_fillImpl(sora::Array* array, int32_t from, int32_t to, int64_t value) {
    sora::fillWith<uint64_t>(array, from, to, value);
}

void Kotlin_FloatArray_fillImpl(sora::Array* array, int32_t from, int32_t to, float value) {
    sora::fillWith<uint32_t>(array, from, to, value);
}

void Kotlin_DoubleArray_fillImpl(sora::Array* array, int32_t from, int32_t to, double value) {
    sora::fillWith<uint64_t>(array, from, to, value);
}

sora::Array* Kotlin_ImmutableBlob_toByteArray(sora::Array* blob, int32_t from, int32_t to) {
    if (from < 0 || to < from || to > static_cast<int32_t>(blob->count)) sora_throw_array_index_out_of_bounds_exception();
    auto* source = blob->elements<uint8_t>() + from;
    auto* array = sora::Array::create(sora_byte_array_type, static_cast<uint32_t>(to - from));
    __builtin_memcpy(array->elements<uint8_t>(), source, static_cast<size_t>(to - from));
    return array;
}

uint8_t* Kotlin_ImmutableBlob_asCPointerImpl(sora::Array* blob, int32_t offset) {
    if (offset < 0 || offset > static_cast<int32_t>(blob->count)) sora_throw_array_index_out_of_bounds_exception();
    return blob->elements<uint8_t>() + offset;
}

sora::Array* Kotlin_emptyArray() { return sora::Array::create(sora_array_type, 0); }

char16_t Kotlin_ByteArray_getCharAt(sora::Array* array, int32_t index) {
    return sora::load<char16_t>(sora::checkedAddress<char16_t>(array, index));
}

void Kotlin_ByteArray_setCharAt(sora::Array* array, int32_t index, char16_t value) {
    sora::store(sora::checkedAddress<char16_t>(array, index), value);
}

int16_t Kotlin_ByteArray_getShortAt(sora::Array* array, int32_t index) {
    return sora::load<int16_t>(sora::checkedAddress<int16_t>(array, index));
}

void Kotlin_ByteArray_setShortAt(sora::Array* array, int32_t index, int16_t value) {
    sora::store(sora::checkedAddress<int16_t>(array, index), value);
}

int32_t Kotlin_ByteArray_getIntAt(sora::Array* array, int32_t index) {
    return sora::load<int32_t>(sora::checkedAddress<int32_t>(array, index));
}

void Kotlin_ByteArray_setIntAt(sora::Array* array, int32_t index, int32_t value) {
    sora::store(sora::checkedAddress<int32_t>(array, index), value);
}

int64_t Kotlin_ByteArray_getLongAt(sora::Array* array, int32_t index) {
    return sora::load<int64_t>(sora::checkedAddress<int64_t>(array, index));
}

void Kotlin_ByteArray_setLongAt(sora::Array* array, int32_t index, int64_t value) {
    sora::store(sora::checkedAddress<int64_t>(array, index), value);
}

float Kotlin_ByteArray_getFloatAt(sora::Array* array, int32_t index) {
    return sora::load<float>(sora::checkedAddress<float>(array, index));
}

void Kotlin_ByteArray_setFloatAt(sora::Array* array, int32_t index, float value) {
    sora::store(sora::checkedAddress<float>(array, index), value);
}

double Kotlin_ByteArray_getDoubleAt(sora::Array* array, int32_t index) {
    return sora::load<double>(sora::checkedAddress<double>(array, index));
}

void Kotlin_ByteArray_setDoubleAt(sora::Array* array, int32_t index, double value) {
    sora::store(sora::checkedAddress<double>(array, index), value);
}

}
