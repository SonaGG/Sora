#include "MemoryMoves.h"

namespace {

using sora::Bytes;
using sora::load;
using sora::store;

using Narrow = sora::VectorMove<16>;
using Wide = sora::VectorMove<32>;

constexpr size_t kWideMinimum = 256;
constexpr size_t kStringInstructionSize = 2048;

#ifdef __x86_64__
[[gnu::always_inline]] inline void copyLarge(void* target, const void* source, size_t size) {
    __asm__ volatile("rep movsb" : "+D"(target), "+S"(source), "+c"(size) : : "memory");
}

[[gnu::always_inline]] inline void fillLarge(void* target, int value, size_t size) {
    __asm__ volatile("rep stosb" : "+D"(target), "+c"(size) : "a"(value) : "memory");
}
#endif

template <typename T>
[[gnu::always_inline]] inline void copyEnds(uint8_t* target, const uint8_t* source, size_t size) {
    auto head = load<T>(source);
    auto tail = load<T>(source + size - sizeof(T));
    store(target, head);
    store(target + size - sizeof(T), tail);
}

template <typename T>
[[gnu::always_inline]] inline void fillEnds(uint8_t* target, uint64_t pattern, size_t size) {
    store(target, static_cast<T>(pattern));
    store(target + size - sizeof(T), static_cast<T>(pattern));
}

#ifdef __x86_64__
bool hasWideVectors() {
    static uint8_t known;
    auto state = __atomic_load_n(&known, __ATOMIC_RELAXED);
    if (!state) {
        uint32_t a = 1, b, c, d;
        __asm__ volatile("cpuid" : "+a"(a), "=b"(b), "=c"(c), "=d"(d));
        constexpr uint32_t kRequired = 3U << 27;
        state = 1;
        if ((c & kRequired) == kRequired) {
            uint32_t low, high;
            __asm__ volatile("xgetbv" : "=a"(low), "=d"(high) : "c"(0));
            if ((low & 6) == 6) state = 2;
        }
        __atomic_store_n(&known, state, __ATOMIC_RELAXED);
    }
    return state == 2;
}

[[gnu::target("avx"), gnu::noinline]] void moveForwardWide(uint8_t* target, const uint8_t* source, size_t size) { Wide::forward(target, source, size); }

[[gnu::target("avx"), gnu::noinline]] void moveBackwardWide(uint8_t* target, const uint8_t* source, size_t size) { Wide::backward(target, source, size); }
#endif

}

extern "C" {

__attribute__((no_builtin("memcpy", "memmove"))) void* memmove(void* destination, const void* origin, size_t size) {
    auto* target = static_cast<uint8_t*>(destination);
    auto* source = static_cast<const uint8_t*>(origin);
    if (size <= 16) {
        if (size >= 8) copyEnds<uint64_t>(target, source, size);
        else if (size >= 4) copyEnds<uint32_t>(target, source, size);
        else if (size >= 2) copyEnds<uint16_t>(target, source, size);
        else if (size) *target = *source;
        return destination;
    }
    if (size <= 2 * sizeof(Bytes)) {
        copyEnds<Bytes>(target, source, size);
        return destination;
    }
    if (size <= Narrow::kStride) {
        Narrow::ends(target, source, size);
        return destination;
    }
    auto distance = static_cast<size_t>(target - source);
    if (size < Narrow::kMinimum) {
        auto head = load<Bytes>(source);
        auto middle = load<Bytes>(source + sizeof(Bytes));
        Narrow::ends(target + size - Narrow::kStride, source + size - Narrow::kStride, Narrow::kStride);
        store(target, head);
        store(target + sizeof(Bytes), middle);
        return destination;
    }
#ifdef __x86_64__
    if (size >= kStringInstructionSize && distance >= size && 0 - distance >= size) {
        copyLarge(target, source, size);
        return destination;
    }
    if (size >= kWideMinimum && hasWideVectors()) {
        if (distance >= size) moveForwardWide(target, source, size);
        else moveBackwardWide(target, source, size);
        return destination;
    }
#endif
    if (distance >= size) Narrow::forward(target, source, size);
    else Narrow::backward(target, source, size);
    return destination;
}

void* memcpy(void* target, const void* source, size_t size) __attribute__((alias("memmove")));

__attribute__((no_builtin("memset"))) void* memset(void* destination, int value, size_t size) {
    auto* target = static_cast<uint8_t*>(destination);
    auto pattern = static_cast<uint8_t>(value) * uint64_t{0x0101010101010101};
    if (size <= 16) {
        if (size >= 8) fillEnds<uint64_t>(target, pattern, size);
        else if (size >= 4) fillEnds<uint32_t>(target, pattern, size);
        else if (size >= 2) fillEnds<uint16_t>(target, pattern, size);
        else if (size) *target = static_cast<uint8_t>(value);
        return destination;
    }
#ifdef __x86_64__
    if (size >= kStringInstructionSize) {
        fillLarge(destination, value, size);
        return destination;
    }
#endif
    auto vector = reinterpret_cast<Bytes>(sora::Words{pattern, pattern});
    for (size_t offset = 0; offset < size - sizeof(Bytes); offset += sizeof(Bytes)) store(target + offset, vector);
    store(target + size - sizeof(Bytes), vector);
    return destination;
}

int memcmp(const void* left, const void* right, size_t size) {
    auto* first = static_cast<const uint8_t*>(left);
    auto* second = static_cast<const uint8_t*>(right);
    size_t offset = 0;
    for (; offset + sizeof(Bytes) <= size; offset += sizeof(Bytes)) {
        auto difference = reinterpret_cast<sora::Words>(load<Bytes>(first + offset) ^ load<Bytes>(second + offset));
        if (difference[0] | difference[1]) break;
    }
    for (; offset + sizeof(uint64_t) <= size; offset += sizeof(uint64_t)) {
        auto a = __builtin_bswap64(load<uint64_t>(first + offset));
        auto b = __builtin_bswap64(load<uint64_t>(second + offset));
        if (a != b) return a < b ? -1 : 1;
    }
    for (; offset < size; ++offset) {
        if (first[offset] != second[offset]) return first[offset] < second[offset] ? -1 : 1;
    }
    return 0;
}

}
