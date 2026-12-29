#include "ReleaseQueue.h"

#include "Threading.h"

namespace sora {

namespace {

__thread bool isReleasing;

}

void ReleaseQueue::add(uintptr_t entry) {
    MutexGuard guard(mutex_);
    if (!isInitialized_) entries_.initialize();
    isInitialized_ = true;
    entries_.push(entry);
    __atomic_fetch_add(&pending_, 1, __ATOMIC_RELAXED);
}

void ReleaseQueue::schedule(dispatch_queue_s* queue) {
    if (isPending() && !__atomic_exchange_n(&isScheduled_, true, __ATOMIC_ACQ_REL)) dispatch_async_f(queue, this, run);
}

void ReleaseQueue::run(void* argument) {
    auto& queue = *static_cast<ReleaseQueue*>(argument);
    __atomic_store_n(&queue.isScheduled_, false, __ATOMIC_RELEASE);
    queue.drain();
}

size_t ReleaseQueue::take(uintptr_t* batch) {
    MutexGuard guard(mutex_);
    size_t count = 0;
    while (count < kBatch && entries_.size()) batch[count++] = entries_.pop();
    return count;
}

void ReleaseQueue::release(uintptr_t entry) {
    if (!(entry & kWeakCell)) return objc_release(reinterpret_cast<id>(entry));
    auto* cell = reinterpret_cast<id*>(entry - kWeakCell);
    objc_destroyWeak(cell);
    freeNative(cell);
}

void ReleaseQueue::drain() {
    if (isReleasing) return;
    isReleasing = true;
    uintptr_t batch[kBatch];
    while (auto count = take(batch)) {
        auto* pool = objc_autoreleasePoolPush();
        for (size_t index = 0; index < count; ++index) release(batch[index]);
        objc_autoreleasePoolPop(pool);
        if (!__atomic_sub_fetch(&pending_, static_cast<uint32_t>(count), __ATOMIC_RELEASE)) wakeAll(&pending_);
    }
    isReleasing = false;
}

void ReleaseQueue::settle() {
    if (isReleasing) return;
    drain();
    while (auto pending = __atomic_load_n(&pending_, __ATOMIC_ACQUIRE)) waitWhileEqual(&pending_, pending, kForever);
}

}
