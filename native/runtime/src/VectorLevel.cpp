#include "VectorLevel.h"

uint32_t sora_vector_level;

extern "C" void sora_limit_vectors(uint32_t level) {
    if (level < sora_vector_level) sora_vector_level = level;
}

#ifdef __x86_64__

namespace sora {

namespace {

constexpr uint32_t kStateSaving = 1U << 27;
constexpr uint32_t kAvx = kStateSaving | 1U << 28;
constexpr uint32_t kBasicWide = 1U << 12 | 1U << 22 | 1U << 29;
constexpr uint32_t kStructuredWide = 1U << 3 | 1U << 5 | 1U << 8;
constexpr uint32_t kStructuredWidest = 1U << 16 | 1U << 17 | 1U << 28 | 1U << 30 | 1U << 31;
constexpr uint32_t kExtendedWide = 1U << 5;
constexpr uint32_t kWideState = 0x06;
constexpr uint32_t kWidestState = 0xE6;
constexpr uint32_t kExtendedLeaf = 0x80000000;

struct Leaf {
    uint32_t a, b, c, d;

    explicit Leaf(uint32_t number) { __asm__ volatile("cpuid" : "=a"(a), "=b"(b), "=c"(c), "=d"(d) : "a"(number), "c"(0)); }
};

bool hasAll(uint32_t value, uint32_t required) { return (value & required) == required; }

}

ProcessorFeatures ProcessorFeatures::read() {
    ProcessorFeatures features{Leaf(1).c, 0, 0, 0};
    if (Leaf(0).a >= 7) features.structured = Leaf(7).b;
    if (Leaf(kExtendedLeaf).a > kExtendedLeaf) features.extended = Leaf(kExtendedLeaf + 1).c;
    if (features.basic & kStateSaving) {
        uint32_t high;
        __asm__ volatile("xgetbv" : "=a"(features.savedState), "=d"(high) : "c"(0));
    }
    return features;
}

VectorLevel ProcessorFeatures::level() const {
    if (!hasAll(basic, kAvx) || !hasAll(savedState, kWideState)) return VectorLevel::kBaseline;
    if (!hasAll(basic, kBasicWide) || !hasAll(structured, kStructuredWide) || !hasAll(extended, kExtendedWide)) return VectorLevel::kAvx;
    if (!hasAll(structured, kStructuredWidest) || !hasAll(savedState, kWidestState)) return VectorLevel::kAvx2;
    return VectorLevel::kAvx512;
}

}

#endif
