#pragma once

#include "ObjectiveApi.h"
#include "ReservedList.h"
#include "Mutex.h"

namespace sora {

class ReleaseQueue {
public:
    static constexpr uintptr_t kWeakCell = 1;

    void add(uintptr_t entry);
    void schedule(dispatch_queue_s* queue);
    void drain();
    void settle();
    bool isPending() const { return __atomic_load_n(&pending_, __ATOMIC_RELAXED); }

private:
    static constexpr size_t kBatch = 64;

    static void run(void* queue);
    static void release(uintptr_t entry);
    size_t take(uintptr_t* batch);

    Mutex mutex_;
    ReservedList<uintptr_t> entries_;
    uint32_t pending_;
    bool isInitialized_;
    bool isScheduled_;
};

}
