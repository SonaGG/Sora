#ifdef __x86_64__

#include "../src/VectorLevel.h"

#include "TestSupport.h"

namespace sora::test {

namespace {

constexpr ProcessorFeatures kWidest{0x7ED8320B, 0xF1BF97A9, 0x75C237FF, 0xE7};

ProcessorFeatures without(uint32_t ProcessorFeatures::* word, uint32_t bits) {
    auto features = kWidest;
    features.*word &= ~bits;
    return features;
}

bool isLimitedTo(VectorLevel level, uint32_t ProcessorFeatures::* word, std::initializer_list<uint32_t> bits) {
    for (auto bit : bits) {
        if (without(word, 1U << bit).level() != level) return false;
    }
    return true;
}

}

void testVectorLevels() {
    EXPECT(kWidest.level() == VectorLevel::kAvx512);
    EXPECT(isLimitedTo(VectorLevel::kBaseline, &ProcessorFeatures::basic, {27, 28}));
    EXPECT(isLimitedTo(VectorLevel::kBaseline, &ProcessorFeatures::savedState, {1, 2}));
    EXPECT(isLimitedTo(VectorLevel::kAvx, &ProcessorFeatures::basic, {12, 22, 29}));
    EXPECT(isLimitedTo(VectorLevel::kAvx, &ProcessorFeatures::structured, {3, 5, 8}));
    EXPECT(isLimitedTo(VectorLevel::kAvx, &ProcessorFeatures::extended, {5}));
    EXPECT(isLimitedTo(VectorLevel::kAvx2, &ProcessorFeatures::structured, {16, 17, 28, 30, 31}));
    EXPECT(isLimitedTo(VectorLevel::kAvx2, &ProcessorFeatures::savedState, {5, 6, 7}));
    EXPECT(ProcessorFeatures{}.level() == VectorLevel::kBaseline);
    EXPECT(sora_vector_level == static_cast<uint32_t>(ProcessorFeatures::read().level()));
}

}

#endif
