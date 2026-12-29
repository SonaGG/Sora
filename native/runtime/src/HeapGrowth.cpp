#include "HeapGrowth.h"

namespace sora {

size_t HeapGrowth::limitAfter(size_t usedBytes) {
    if (isTuned) {
        auto target = static_cast<double>(usedBytes) / utilization;
        if (target < static_cast<double>(minimumBytes)) target = static_cast<double>(minimumBytes);
        targetBytes = target < static_cast<double>(maximumBytes) ? static_cast<int64_t>(target) : maximumBytes;
    }
    return limit(usedBytes);
}

size_t HeapGrowth::limit(size_t usedBytes) const {
    auto trigger = static_cast<double>(targetBytes) * coefficient;
    auto least = static_cast<int64_t>(usedBytes) + kSlack;
    auto most = static_cast<double>(INT64_MAX / 2);
    auto bytes = static_cast<int64_t>(trigger < most ? trigger : most);
    return static_cast<size_t>(bytes > least ? bytes : least);
}

}
