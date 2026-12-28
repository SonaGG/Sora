#pragma once

#include "Vector.h"

namespace sora {

template <size_t kWidth>
struct VectorMove {
    using Vector = uint8_t __attribute__((vector_size(kWidth)));

    struct [[gnu::packed, gnu::may_alias]] Unaligned {
        Vector value;
    };

    static constexpr size_t kStride = 4 * kWidth;
    static constexpr size_t kMinimum = kStride + kWidth;

    [[gnu::always_inline]] static const Unaligned& at(const uint8_t* address) { return *reinterpret_cast<const Unaligned*>(address); }

    [[gnu::always_inline]] static Unaligned& at(uint8_t* address) { return *reinterpret_cast<Unaligned*>(address); }

    [[gnu::always_inline]] static void stride(uint8_t* target, const uint8_t* source) {
        Vector first = at(source).value;
        Vector second = at(source + kWidth).value;
        Vector third = at(source + 2 * kWidth).value;
        Vector fourth = at(source + 3 * kWidth).value;
        at(target).value = first;
        at(target + kWidth).value = second;
        at(target + 2 * kWidth).value = third;
        at(target + 3 * kWidth).value = fourth;
    }

    [[gnu::always_inline]] static void ends(uint8_t* target, const uint8_t* source, size_t size) {
        Vector first = at(source).value;
        Vector second = at(source + kWidth).value;
        Vector third = at(source + size - 2 * kWidth).value;
        Vector fourth = at(source + size - kWidth).value;
        at(target).value = first;
        at(target + kWidth).value = second;
        at(target + size - 2 * kWidth).value = third;
        at(target + size - kWidth).value = fourth;
    }

    [[gnu::always_inline]] static void forward(uint8_t* target, const uint8_t* source, size_t size) {
        Vector head = at(source).value;
        Vector first = at(source + size - kStride).value;
        Vector second = at(source + size - 3 * kWidth).value;
        Vector third = at(source + size - 2 * kWidth).value;
        Vector fourth = at(source + size - kWidth).value;
        size_t offset = kWidth - (reinterpret_cast<uintptr_t>(target) & (kWidth - 1));
        for (; offset + kStride < size; offset += kStride) stride(target + offset, source + offset);
        at(target).value = head;
        at(target + size - kStride).value = first;
        at(target + size - 3 * kWidth).value = second;
        at(target + size - 2 * kWidth).value = third;
        at(target + size - kWidth).value = fourth;
    }

    [[gnu::always_inline]] static void backward(uint8_t* target, const uint8_t* source, size_t size) {
        Vector first = at(source).value;
        Vector second = at(source + kWidth).value;
        Vector third = at(source + 2 * kWidth).value;
        Vector fourth = at(source + 3 * kWidth).value;
        Vector tail = at(source + size - kWidth).value;
        size_t offset = size - (reinterpret_cast<uintptr_t>(target + size) & (kWidth - 1));
        for (; offset > kStride; offset -= kStride) stride(target + offset - kStride, source + offset - kStride);
        at(target).value = first;
        at(target + kWidth).value = second;
        at(target + 2 * kWidth).value = third;
        at(target + 3 * kWidth).value = fourth;
        at(target + size - kWidth).value = tail;
    }
};

}
