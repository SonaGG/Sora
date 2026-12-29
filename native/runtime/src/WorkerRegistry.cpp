#include "WorkerRegistry.h"

#include "JobPool.h"
#include "KotlinCalls.h"
#include "Outside.h"
#include "Threading.h"

namespace sora {

WorkerRegistry workers;

Worker* WorkerRegistry::find(Worker* list, int32_t id) {
    while (list && list->id != id) list = list->next;
    return list;
}

void WorkerRegistry::remove(Worker*& list, Worker& worker) {
    for (auto** link = &list; *link; link = &(*link)->next) {
        if (*link != &worker) continue;
        *link = worker.next;
        return;
    }
}

Worker* WorkerRegistry::create(bool reportsFailures, ReferenceSlot* name) {
    prepareSynchronization();
    auto* worker = createNative<Worker>({.reportsFailures = reportsFailures, .name = name});
    MutexGuard guard(mutex_);
    worker->id = ++lastWorker_;
    worker->next = workers_;
    workers_ = worker;
    return worker;
}

int32_t WorkerRegistry::start(bool reportsFailures, ReferenceSlot* name) {
    auto* worker = create(reportsFailures, name);
    auto id = worker->id;
    if (!startThread(run, worker)) fail("cannot start a thread");
    return id;
}

Worker& WorkerRegistry::current() {
    auto& thread = sora_thread;
    if (!thread.worker) {
        thread.worker = create(true, nullptr);
        thread.worker->threadId = threadIdentifier();
        thread.beforeDetach = leaveThread;
    }
    return *thread.worker;
}

void WorkerRegistry::leaveThread() {
    auto* worker = sora_thread.worker;
    sora_thread.worker = nullptr;
    workers.cancelJobs(*worker);
    freeNative(worker);
}

void WorkerRegistry::run(void* argument) {
    auto* worker = static_cast<Worker*>(argument);
    world.attach();
    sora_thread.worker = worker;
    __atomic_store_n(&worker->threadId, threadIdentifier(), __ATOMIC_RELEASE);
    while (workers.process(*worker, true) != Job::kTerminate) {}
    workers.cancelJobs(*worker);
    sora_thread.worker = nullptr;
    world.detach();
    {
        MutexGuard guard(workers.mutex_);
        remove(workers.finishing_, *worker);
        __atomic_fetch_add(&workers.finished_, 1, __ATOMIC_RELEASE);
    }
    wakeAll(&workers.finished_);
    freeNative(worker);
}

void WorkerRegistry::cancelJobs(Worker& worker) {
    mutex_.lock();
    remove(workers_, worker);
    worker.promote(INT64_MAX);
    mutex_.unlock();
    while (auto* job = worker.dequeue()) {
        if (job->argument) heap.references().dispose(job->argument);
        if (job->future) complete(job->future, Future::kCancelled, nullptr);
        freeNative(job);
    }
    if (worker.name) heap.references().dispose(worker.name);
}

Future* WorkerRegistry::createFuture() {
    auto* future = createNative<Future>({.id = ++lastFuture_, .state = Future::kScheduled});
    auto*& bucket = futures_[static_cast<uint32_t>(future->id) % kBuckets];
    future->next = bucket;
    return bucket = future;
}

Future* WorkerRegistry::schedule(int32_t id, Job job, bool toFront) {
    Worker* worker;
    Future* future;
    {
        MutexGuard guard(mutex_);
        worker = find(workers_, id);
        if (!worker) return nullptr;
        future = job.future = createFuture();
        worker->enqueue(createNative(job), toFront);
        worker->notify();
    }
    wakeOne(&worker->signal);
    return future;
}

bool WorkerRegistry::scheduleAfter(int32_t id, ReferenceSlot* operation, int64_t microseconds) {
    auto due = nanosecondsOf(microseconds, 1000);
    auto now = monotonicNanoseconds();
    due = due > INT64_MAX - now ? INT64_MAX : due + now;
    Worker* worker;
    {
        MutexGuard guard(mutex_);
        worker = find(workers_, id);
        if (!worker) return false;
        auto* job = createNative<Job>({.kind = Job::kDelayed, .due = due, .argument = operation});
        if (microseconds) worker->delay(job);
        else worker->enqueue(job, false);
        worker->notify();
    }
    wakeOne(&worker->signal);
    return true;
}

bool WorkerRegistry::await(Worker& worker, int64_t nanoseconds) {
    auto now = monotonicNanoseconds();
    auto deadline = nanoseconds < 0 || nanoseconds > INT64_MAX - now ? INT64_MAX : now + nanoseconds;
    for (;; now = monotonicNanoseconds()) {
        mutex_.lock();
        worker.promote(now);
        bool hasJobs = worker.first;
        auto next = worker.delayed && worker.delayed->due < deadline ? worker.delayed->due : deadline;
        auto signal = __atomic_load_n(&worker.signal, __ATOMIC_ACQUIRE);
        mutex_.unlock();
        if (hasJobs || now >= deadline) return hasJobs;
        auto pause = next == INT64_MAX ? kForever : next - now;
        outside([&] { waitWhileEqual(&worker.signal, signal, pause); });
    }
}

Job* WorkerRegistry::take(Worker& worker) {
    auto now = monotonicNanoseconds();
    MutexGuard guard(mutex_);
    worker.promote(now);
    return worker.dequeue();
}

Job::Kind WorkerRegistry::process(Worker& worker, bool isBlocking) {
    if (worker.isTerminated) return Job::kTerminate;
    if (isBlocking) await(worker, kForever);
    auto* job = take(worker);
    if (!job) return Job::kNone;
    if (job->awaitsDelayed && __atomic_load_n(&worker.delayed, __ATOMIC_RELAXED)) {
        if (isBlocking) await(worker, kForever);
        MutexGuard guard(mutex_);
        worker.enqueue(job, false);
        return Job::kNone;
    }
    auto current = *job;
    freeNative(job);
    if (current.kind == Job::kTerminate) terminate(worker, current.future);
    else execute(worker, current);
    return current.kind;
}

void WorkerRegistry::terminate(Worker& worker, Future* future) {
    worker.isTerminated = true;
    {
        MutexGuard guard(mutex_);
        remove(workers_, worker);
        if (!sora_thread.beforeDetach) {
            worker.next = finishing_;
            finishing_ = &worker;
        }
    }
    complete(future, Future::kComputed, nullptr);
}

void WorkerRegistry::execute(Worker& worker, Job& job) {
    JobPool pool;
    if (job.kind == Job::kDelayed) {
        auto* failure = sora_run_operation(job.argument);
        if (failure && worker.reportsFailures) Kotlin_processUnhandledException(failure);
        return;
    }
    ReferenceSlot* result = nullptr;
    auto* failure = sora_run_job(job.function, job.argument, &result);
    if (failure && worker.reportsFailures) sora_report_unhandled(failure);
    complete(job.future, failure ? Future::kThrown : Future::kComputed, result);
}

void WorkerRegistry::complete(Future* future, Future::State state, ReferenceSlot* result) {
    {
        MutexGuard guard(mutex_);
        future->result = result;
        __atomic_store_n(&future->state, state, __ATOMIC_RELEASE);
        __atomic_fetch_add(&version_, 1, __ATOMIC_RELEASE);
    }
    wakeAll(&future->state);
    wakeAll(&version_);
}

}
