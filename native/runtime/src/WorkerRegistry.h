#pragma once

#include "Array.h"
#include "Worker.h"

namespace sora {

class WorkerRegistry {
public:
    int32_t start(bool reportsFailures, ReferenceSlot* name);
    Worker& current();
    Future* schedule(int32_t id, Job job, bool toFront);
    bool scheduleAfter(int32_t id, ReferenceSlot* operation, int64_t microseconds);
    bool await(Worker& worker, int64_t nanoseconds);
    Job::Kind process(Worker& worker, bool isBlocking);
    uint32_t stateOf(int32_t futureId);
    bool consume(int32_t futureId, uint32_t& state, ReferenceSlot*& result);
    bool awaitAnyFuture(uint32_t version, int32_t milliseconds);
    uint32_t version() const { return __atomic_load_n(&version_, __ATOMIC_ACQUIRE); }
    void awaitTermination(int32_t id);
    bool describe(int32_t id, ReferenceSlot*& name, uint64_t& threadId);
    Array* activeWorkers();

private:
    static constexpr size_t kBuckets = 256;

    static void run(void* worker);
    static void leaveThread();
    static Worker* find(Worker* list, int32_t id);
    static void remove(Worker*& list, Worker& worker);
    Worker* create(bool reportsFailures, ReferenceSlot* name);
    Future* createFuture();
    void execute(Worker& worker, Job& job);
    Job* take(Worker& worker);
    void terminate(Worker& worker, Future* future);
    void complete(Future* future, Future::State state, ReferenceSlot* result);
    void cancelJobs(Worker& worker);

    Mutex mutex_;
    Worker* workers_;
    Worker* finishing_;
    Future* futures_[kBuckets];
    int32_t lastWorker_;
    int32_t lastFuture_;
    uint32_t version_;
    uint32_t finished_;
};

extern WorkerRegistry workers;

}
