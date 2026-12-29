#pragma once

#include <cstdint>

extern "C" uint32_t sora_vector_level;

namespace sora {

enum class VectorLevel : uint32_t { kBaseline, kAvx, kAvx2, kAvx512 };

struct ProcessorFeatures {
    uint32_t basic;
    uint32_t structured;
    uint32_t extended;
    uint32_t savedState;

    static ProcessorFeatures read();

    VectorLevel level() const;
};

}
