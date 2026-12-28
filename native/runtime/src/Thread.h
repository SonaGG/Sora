#pragma once

#include <cstddef>
#include <cstdint>

namespace sora {

struct Object;
struct RootScope;
struct ForeignChunk;

#ifdef _WIN32
constexpr size_t kThreadAlignment = 64;
#else
constexpr size_t kThreadAlignment = 8;
#endif

struct alignas(kThreadAlignment) Thread {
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
