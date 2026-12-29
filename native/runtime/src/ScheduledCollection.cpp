#include "Heap.h"
#include "Outside.h"
#include "Platform.h"
#include "Threading.h"

namespace sora {

namespace {

constexpr int64_t kShortestWait = 1'000'000;
constexpr int64_t kLongestWait = 16'000'000;

uint32_t finishers;

void finish() {
    int64_t wait = kShortestWait;
    while (heap.isMarkingPending()) {
        outside([wait] {
            uint32_t never = 0;
            waitWhileEqual(&never, 0, wait);
        });
        if (heap.canAdvanceMarking()) heap.collectYoung();
        else if (wait < kLongestWait) wait *= 2;
    }
}

bool enterFinisher() { return !__atomic_exchange_n(&finishers, 1, __ATOMIC_SEQ_CST); }

void run(void*) {
    world.attach();
    do {
        finish();
        __atomic_store_n(&finishers, 0, __ATOMIC_SEQ_CST);
    } while (heap.isMarkingPending() && enterFinisher());
    world.detach();
}

}

}

extern "C" void Kotlin_native_internal_GC_schedule() {
    sora::heap.requestMarking();
    if (sora::enterFinisher() && !sora::startThread(sora::run, nullptr)) {
        __atomic_store_n(&sora::finishers, 0, __ATOMIC_SEQ_CST);
        sora::heap.collectFully();
    }
}
