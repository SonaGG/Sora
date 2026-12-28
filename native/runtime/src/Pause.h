#pragma once

#include <cstdint>

namespace sora {

struct Pause {
    int64_t requestTime;
    int64_t startTime;
    int64_t endTime;
};

}
