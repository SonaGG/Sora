#pragma once

#include <cstdint>

namespace sora {

struct RootScope;

struct alignas(64) Thread {
    uint8_t* top;
    uint8_t* limit;
    RootScope* roots;
    uint64_t reserved[5];
};

static_assert(sizeof(Thread) == 64);

}

extern "C" __thread sora::Thread sora_thread;
