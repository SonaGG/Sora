#include "Array.h"
#include "Exceptions.h"
#include "String.h"

namespace {

template <typename T>
T* addressOf(sora::Array* array, int32_t index) {
    if (static_cast<uint32_t>(index) >= array->count) sora_throw_array_index_out_of_bounds_exception();
    return array->elements<T>() + index;
}

}

extern "C" {

int8_t* Kotlin_Arrays_getByteArrayAddressOfElement(sora::Array* array, int32_t index) { return addressOf<int8_t>(array, index); }

char16_t* Kotlin_Arrays_getCharArrayAddressOfElement(sora::Array* array, int32_t index) { return addressOf<char16_t>(array, index); }

int16_t* Kotlin_Arrays_getShortArrayAddressOfElement(sora::Array* array, int32_t index) { return addressOf<int16_t>(array, index); }

int32_t* Kotlin_Arrays_getIntArrayAddressOfElement(sora::Array* array, int32_t index) { return addressOf<int32_t>(array, index); }

int64_t* Kotlin_Arrays_getLongArrayAddressOfElement(sora::Array* array, int32_t index) { return addressOf<int64_t>(array, index); }

float* Kotlin_Arrays_getFloatArrayAddressOfElement(sora::Array* array, int32_t index) { return addressOf<float>(array, index); }

double* Kotlin_Arrays_getDoubleArrayAddressOfElement(sora::Array* array, int32_t index) { return addressOf<double>(array, index); }

}
