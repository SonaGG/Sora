#include "KotlinCalls.h"
#include "Outside.h"
#include "Threading.h"
#include "WorkerRegistry.h"

namespace {

sora::Worker& own(int32_t id) {
    auto* worker = sora_thread.worker;
    if (!worker || worker->id != id || worker->isTerminated) sora_throw_wrong_worker();
    return *worker;
}

int32_t scheduled(sora::Future* future) {
    if (!future) sora_throw_worker_terminated();
    return future->id;
}

}

extern "C" {

int32_t Kotlin_Worker_startInternal(bool reportsFailures, sora::ReferenceSlot* name) { return sora::workers.start(reportsFailures, name); }

int32_t Kotlin_Worker_currentInternal() { return sora::workers.current().id; }

int32_t Kotlin_Worker_requestTerminationWorkerInternal(int32_t id, bool processesJobs) {
    return scheduled(sora::workers.schedule(id, {.kind = sora::Job::kTerminate, .awaitsDelayed = processesJobs}, !processesJobs));
}

int32_t Kotlin_Worker_executeInternal(int32_t id, sora::ReferenceSlot* argument, void* job) {
    return scheduled(sora::workers.schedule(id, {.kind = sora::Job::kRegular, .function = job, .argument = argument}, false));
}

void Kotlin_Worker_executeAfterInternal(int32_t id, sora::ReferenceSlot* operation, int64_t microseconds) {
    if (!sora::workers.scheduleAfter(id, operation, microseconds)) sora_throw_worker_terminated();
}

bool Kotlin_Worker_processQueueInternal(int32_t id) {
    return sora::workers.process(own(id), false) > sora::Job::kTerminate;
}

bool Kotlin_Worker_parkInternal(int32_t id, int64_t microseconds, bool processes) {
    auto& worker = own(id);
    bool arrived = sora::workers.await(worker, microseconds < 0 ? sora::kForever : sora::nanosecondsOf(microseconds, 1000));
    if (!processes || !arrived) return arrived;
    return sora::workers.process(worker, false) > sora::Job::kTerminate;
}

sora::ReferenceSlot* Kotlin_Worker_getNameInternal(int32_t id) {
    sora::ReferenceSlot* name;
    uint64_t threadId;
    if (!sora::workers.describe(id, name, threadId)) sora_throw_worker_terminated();
    return name;
}

uint64_t Kotlin_Worker_getPlatformThreadIdInternal(int32_t id) {
    sora::ReferenceSlot* name;
    uint64_t threadId;
    if (!sora::workers.describe(id, name, threadId)) sora_throw_worker_terminated();
    return threadId;
}

int32_t Kotlin_Worker_stateOfFuture(int32_t id) { return static_cast<int32_t>(sora::workers.stateOf(id)); }

sora::ReferenceSlot* Kotlin_Worker_consumeFuture(int32_t id) {
    uint32_t state;
    sora::ReferenceSlot* result;
    if (!sora::workers.consume(id, state, result)) sora_throw_invalid_future();
    if (state == sora::Future::kThrown) sora_throw_invalid_future();
    return result;
}

bool Kotlin_Worker_waitForAnyFuture(int32_t version, int32_t milliseconds) {
    return sora::workers.awaitAnyFuture(static_cast<uint32_t>(version), milliseconds);
}

int32_t Kotlin_Worker_versionToken() { return static_cast<int32_t>(sora::workers.version()); }

void Kotlin_Worker_waitTermination(int32_t id) { sora::workers.awaitTermination(id); }

sora::Object* Kotlin_Worker_getActiveWorkersInternal() { return sora::workers.activeWorkers(); }

}
