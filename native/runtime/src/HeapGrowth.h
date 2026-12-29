#pragma once

#include <cstddef>
#include <cstdint>

namespace sora {

struct HeapGrowth {
    static constexpr int64_t kSlack = 4 << 20;

    bool isTuned;
    double utilization;
    double coefficient;
    int64_t minimumBytes;
    int64_t maximumBytes;
    int64_t targetBytes;

    size_t limitAfter(size_t usedBytes);
    size_t limit(size_t usedBytes) const;
};

}
