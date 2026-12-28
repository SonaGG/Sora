#pragma once

#include <cstdint>

namespace sora {

struct alignas(64) Thread {
    uint8_t* top;
    uint8_t* limit;
    uint64_t reserved[6];
};

static_assert(sizeof(Thread) == 64);

}

extern "C" __thread sora::Thread sora_thread;
