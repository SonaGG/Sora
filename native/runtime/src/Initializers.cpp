#include "Outside.h"
#include "Threading.h"

namespace sora {

enum Initialization : uint32_t { kPending, kDone, kFailed };

constexpr uint32_t kAwaited = 1;

bool isRunning(uint32_t state) { return state > kFailed; }

}

extern "C" {

uint32_t sora_begin_initialization(uint32_t* state) {
    auto self = sora_thread.identity;
    auto current = __atomic_load_n(state, __ATOMIC_ACQUIRE);
    for (;;) {
        if (current == sora::kPending) {
            if (__atomic_compare_exchange_n(state, &current, self, false, __ATOMIC_ACQUIRE, __ATOMIC_ACQUIRE)) return sora::kPending;
            continue;
        }
        if (!sora::isRunning(current)) return current;
        if ((current & ~sora::kAwaited) == self) return sora::kDone;
        auto awaited = current | sora::kAwaited;
        if (current != awaited && !__atomic_compare_exchange_n(state, &current, awaited, false, __ATOMIC_ACQUIRE, __ATOMIC_ACQUIRE)) continue;
        sora::outside([&] { sora::waitWhileEqual(state, awaited, sora::kForever); });
        current = __atomic_load_n(state, __ATOMIC_ACQUIRE);
    }
}

void sora_end_initialization(uint32_t* state, uint32_t result) {
    if (__atomic_exchange_n(state, result, __ATOMIC_ACQ_REL) & sora::kAwaited) sora::wakeAll(state);
}

}
