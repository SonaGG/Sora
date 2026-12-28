#pragma once

#include <cstddef>
#include <cstdint>

namespace sora {

constexpr size_t kVectorSize = 16;

using Bytes = uint8_t __attribute__((vector_size(kVectorSize)));
using Units = uint16_t __attribute__((vector_size(kVectorSize)));
using Words = uint64_t __attribute__((vector_size(kVectorSize)));

template <typename V>
[[gnu::always_inline]] inline V load(const void* address) {
    V value;
    __builtin_memcpy_inline(&value, address, sizeof(V));
    return value;
}

template <typename V>
[[gnu::always_inline]] inline void store(void* address, V value) {
    __builtin_memcpy_inline(address, &value, sizeof(V));
}

template <typename T>
struct VectorOf;

template <>
struct VectorOf<uint8_t> {
    using Type = Bytes;
    using Bits = bool __attribute__((ext_vector_type(16)));
    using Mask = uint16_t;
};

template <>
struct VectorOf<char16_t> {
    using Type = Units;
    using Bits = bool __attribute__((ext_vector_type(8)));
    using Mask = uint8_t;
};

template <typename T>
[[gnu::always_inline]] inline typename VectorOf<T>::Type splat(T value) {
    return typename VectorOf<T>::Type{} + static_cast<__typeof__(typename VectorOf<T>::Type{}[0])>(value);
}

template <typename T, typename Comparison>
[[gnu::always_inline]] inline uint32_t maskOf(Comparison comparison) {
    auto bits = __builtin_convertvector(comparison, typename VectorOf<T>::Bits);
    return __builtin_bit_cast(typename VectorOf<T>::Mask, bits);
}

}
