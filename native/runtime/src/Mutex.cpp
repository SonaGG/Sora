#include "Mutex.h"

#include "Threading.h"

namespace sora {

namespace {

constexpr int kSpins = 64;

}

void Mutex::lockSlowly() {
    for (int spin = 0; spin < kSpins; ++spin) {
        pauseProcessor();
        uint32_t expected = kFree;
        if (__atomic_load_n(&state_, __ATOMIC_RELAXED) == kFree &&
            __atomic_compare_exchange_n(&state_, &expected, kHeld, false, __ATOMIC_ACQUIRE, __ATOMIC_RELAXED)) {
            return;
        }
    }
    while (__atomic_exchange_n(&state_, kContended, __ATOMIC_ACQUIRE) != kFree) waitWhileEqual(&state_, kContended, kForever);
}

void Mutex::wake() { wakeOne(&state_); }

}
