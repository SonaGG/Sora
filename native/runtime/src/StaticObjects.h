#pragma once

#include <cstdint>

namespace sora {

struct StaticObjects {
    uint32_t count;
    uint32_t addresses[];
};

}

extern "C" __attribute__((weak)) const sora::StaticObjects sora_static_objects;
