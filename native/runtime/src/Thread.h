#pragma once

#include <cstdint>

namespace sora {

struct Object;
struct RootScope;
struct ForeignChunk;

struct alignas(64) Thread {
    uint8_t* top;
    uint8_t* limit;
    RootScope* roots;
    Object* exception;
    uint8_t* foreignTop;
    ForeignChunk* foreignChunk;
    uint64_t reserved[2];
};

static_assert(sizeof(Thread) == 64);

}

extern "C" __thread sora::Thread sora_thread;
