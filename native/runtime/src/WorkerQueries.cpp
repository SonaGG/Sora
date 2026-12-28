#include "Outside.h"
#include "Threading.h"
#include "RootScope.h"
#include "WorkerRegistry.h"

namespace sora {

uint32_t WorkerRegistry::stateOf(int32_t futureId) {
    MutexGuard guard(mutex_);
    auto* future = futures_[static_cast<uint32_t>(futureId) % kBuckets];
    while (future && future->id != futureId) future = future->next;
    return future ? future->state : Future::kInvalid;
}

bool WorkerRegistry::consume(int32_t futureId, uint32_t& state, ReferenceSlot*& result) {
    auto** bucket = &futures_[static_cast<uint32_t>(futureId) % kBuckets];
    mutex_.lock();
    auto* future = *bucket;
    while (future && future->id != futureId) future = future->next;
    if (future) ++future->waiters;
    mutex_.unlock();
    if (!future) return false;
    if (__atomic_load_n(&future->state, __ATOMIC_ACQUIRE) == Future::kScheduled) {
        outside([future] {
            while (__atomic_load_n(&future->state, __ATOMIC_ACQUIRE) == Future::kScheduled) {
                waitWhileEqual(&future->state, Future::kScheduled, kForever);
            }
        });
    }
    MutexGuard guard(mutex_);
    state = future->state;
    result = future->result;
    future->result = nullptr;
    for (auto** link = bucket; *link; link = &(*link)->next) {
        if (*link != future) continue;
        *link = future->next;
        break;
    }
    if (!--future->waiters) freeNative(future);
    return true;
}

bool WorkerRegistry::awaitAnyFuture(uint32_t version, int32_t milliseconds) {
    if (version != this->version()) return false;
    auto timeout = milliseconds < 0 ? kForever : nanosecondsOf(milliseconds, 1'000'000);
    outside([&] { waitWhileEqual(&version_, version, timeout); });
    return true;
}

void WorkerRegistry::awaitTermination(int32_t id) {
    for (;;) {
        mutex_.lock();
        bool isFinishing = find(finishing_, id);
        auto finished = __atomic_load_n(&finished_, __ATOMIC_ACQUIRE);
        mutex_.unlock();
        if (!isFinishing) return;
        outside([&] { waitWhileEqual(&finished_, finished, kForever); });
    }
}

bool WorkerRegistry::describe(int32_t id, ReferenceSlot*& name, uint64_t& threadId) {
    MutexGuard guard(mutex_);
    auto* worker = find(workers_, id);
    if (!worker) return false;
    name = worker->name;
    threadId = __atomic_load_n(&worker->threadId, __ATOMIC_ACQUIRE);
    return true;
}

Array* WorkerRegistry::activeWorkers() {
    for (uint32_t capacity = 16;; capacity *= 2) {
        auto* identifiers = Array::create(sora_int_array_type, capacity);
        uint32_t count = 0;
        {
            MutexGuard guard(mutex_);
            for (auto* worker = workers_; worker; worker = worker->next, ++count) {
                if (count < capacity) identifiers->elements<int32_t>()[count] = worker->id;
            }
        }
        if (count > capacity) continue;
        if (count == capacity) return identifiers;
        RootScope scope(reinterpret_cast<Object**>(&identifiers), 1);
        auto* result = Array::create(sora_int_array_type, count);
        __builtin_memcpy(result->elements<int32_t>(), identifiers->elements<int32_t>(), count * sizeof(int32_t));
        return result;
    }
}

}
