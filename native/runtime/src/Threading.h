#pragma once

#include <cstdint>

namespace sora {

constexpr int64_t kForever = -1;

bool waitWhileEqual(const uint32_t* address, uint32_t value, int64_t nanoseconds);
void wakeOne(const uint32_t* address);
void wakeAll(const uint32_t* address);
void yieldProcessor();
void prepareSynchronization();
void synchronizeProcessors();
bool startThread(void (*routine)(void*), void* argument);

inline void pauseProcessor() {
#ifdef __x86_64__
    __builtin_ia32_pause();
#else
    __asm__ volatile("isb");
#endif
}

}
