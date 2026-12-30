#include "Heap.h"
#include "Thread.h"

namespace sora {

void YoungLog::add(const Pause& pause) {
    auto length = pause.endTime - pause.requestTime;
    store(count_, count_ + 1);
    store(totalPause_, totalPause_ + length);
    if (length > longestPause_) store(longestPause_, length);
}

}

extern "C" {

int64_t sora_young_count(sora::Object*) { return sora::heap.youngLog().count(); }

int64_t sora_young_total_pause(sora::Object*) { return sora::heap.youngLog().totalPause(); }

int64_t sora_young_longest_pause(sora::Object*) { return sora::heap.youngLog().longestPause(); }

int64_t sora_allocated_bytes(sora::Object*) {
    return sora::heap.youngLog().allocatedBytes() + (sora_thread.top - sora_thread.counted);
}

int64_t sora_surviving_bytes(sora::Object*) { return sora::heap.youngLog().survivingBytes(); }

bool sora_counts_collections(sora::Object*) { return true; }

}
