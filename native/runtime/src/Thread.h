#pragma once

#include <cstddef>
#include <cstdint>

namespace sora {

struct Object;
struct RootScope;
struct ForeignChunk;
struct Interruption;
class Frame;
struct Worker;

#ifdef _WIN32
constexpr size_t kThreadAlignment = 64;
#else
constexpr size_t kThreadAlignment = 8;
#endif

struct alignas(kThreadAlignment) Thread {
    enum State : uint32_t { kDetached, kRunning, kOutside };

    uint8_t* top;
    uint8_t* limit;
    RootScope* roots;
    Object* exception;
    uintptr_t anchorStack;
    uintptr_t anchorAddress;
    uint32_t state;
    uint32_t identity;
    Object* locals;
    uint8_t* bufferEnd;
    Object** loggedNext;
    Object** loggedEnd;
    uint8_t* foreignTop;
    ForeignChunk* foreignChunk;
    const Frame* frame;
    const Interruption* interruption;
    Thread* next;
    Worker* worker;
    void (*beforeDetach)();
    uint8_t* counted;

    void setState(State value) { __atomic_store_n(&state, value, __ATOMIC_RELEASE); }
    bool isRunning() const { return __atomic_load_n(&state, __ATOMIC_ACQUIRE) == kRunning; }

    size_t takeUncounted() {
        auto bytes = static_cast<size_t>(top - counted);
        counted = top;
        return bytes;
    }

    void resetBuffers() {
        top = limit = bufferEnd = counted = nullptr;
        loggedNext = loggedEnd = nullptr;
    }
};

static_assert(offsetof(Thread, anchorStack) == 32 && offsetof(Thread, anchorAddress) == 40 && offsetof(Thread, state) == 48 && offsetof(Thread, locals) == 56);

}

extern "C" __thread sora::Thread sora_thread;
