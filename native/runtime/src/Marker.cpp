#include "Marker.h"

#include "Threading.h"

uint32_t sora_marking;

namespace sora {

void Marker::visitRoot(void* marker, uintptr_t* slot) { static_cast<Marker*>(marker)->add(reinterpret_cast<Object*>(*slot)); }

void Marker::begin() {
    if (!workerCount_) startWorkers();
    isActive_ = true;
    for (uint32_t index = 0; index < workerCount_; ++index) workers_[index].resetCount();
    sora_marking = true;
}

void Marker::startWorkers() {
    added_.initialize();
    shared_.initialize();
    auto quarter = static_cast<uint32_t>(processorCount()) / 4;
    auto wanted = quarter < 1 ? 1 : quarter < kMaxWorkers ? quarter : kMaxWorkers;
    for (; workerCount_ < wanted; ++workerCount_) {
        auto& worker = workers_[workerCount_];
        worker.initialize(*this, *space_);
        if (!startThread(run, &worker)) break;
    }
    if (!workerCount_) fail("cannot start a thread");
}

void Marker::add(Object* object) {
    if (!space_->isMarkable(object) || space_->marks().isMarked(object)) return;
    MutexGuard guard(mutex_);
    added_.push(object);
}

void Marker::addReferences(Object* object) {
    object->visitReferences([this](CompressedReference& reference) { add(decompress<Object>(reference)); });
    if (added_.size() >= kWakeSize && __atomic_load_n(&idle_, __ATOMIC_RELAXED)) wake();
}

void Marker::wake() {
    __atomic_fetch_add(&signal_, 1, __ATOMIC_RELEASE);
    wakeAll(&signal_);
}

bool Marker::finish() {
    mutex_.lock();
    auto isReady = idle_ == workerCount_ && added_.size() < kWakeSize && !shared_.size();
    if (isReady) {
        isFinishing_ = true;
        takeBatch(workers_[0]);
        workers_[0].drain();
        isFinishing_ = false;
        end();
    }
    mutex_.unlock();
    if (!isReady) wake();
    return isReady;
}

void Marker::cancel() {
    mutex_.lock();
    __atomic_store_n(&isCancelled_, true, __ATOMIC_RELAXED);
    while (idle_ < workerCount_) {
        mutex_.unlock();
        yieldProcessor();
        mutex_.lock();
    }
    isCancelled_ = false;
    end();
    mutex_.unlock();
}

size_t Marker::markedObjects() const {
    size_t count = 0;
    for (uint32_t index = 0; index < workerCount_; ++index) count += workers_[index].visitedCount();
    return count;
}

void Marker::end() {
    added_.clear();
    shared_.clear();
    isActive_ = false;
    sora_marking = false;
}

void Marker::run(void* argument) {
    auto& worker = *static_cast<MarkWorker*>(argument);
    for (;;) {
        worker.marker().awaitWork(worker);
        worker.drain();
    }
}

void Marker::awaitWork(MarkWorker& worker) {
    mutex_.lock();
    worker.clear();
    __atomic_store_n(&idle_, idle_ + 1, __ATOMIC_RELAXED);
    while (!hasWork()) {
        auto signal = __atomic_load_n(&signal_, __ATOMIC_RELAXED);
        mutex_.unlock();
        waitWhileEqual(&signal_, signal, kForever);
        mutex_.lock();
    }
    __atomic_store_n(&idle_, idle_ - 1, __ATOMIC_RELAXED);
    takeBatch(worker);
    mutex_.unlock();
}

void Marker::takeBatch(MarkWorker& worker) {
    for (size_t count = 0; count < kBatch && shared_.size(); ++count) worker.accept(shared_.pop());
    for (size_t count = 0; count < kBatch && added_.size(); ++count) worker.mark(added_.pop());
}

bool Marker::shouldContinue(MarkWorker& worker) {
    if (__atomic_load_n(&isCancelled_, __ATOMIC_RELAXED)) return false;
    if (!isFinishing_ && worker.pendingCount() >= kMinimumDonation && __atomic_load_n(&idle_, __ATOMIC_RELAXED)) donate(worker);
    return true;
}

void Marker::donate(MarkWorker& worker) {
    mutex_.lock();
    for (size_t count = worker.pendingCount() / 2; count; --count) shared_.push(worker.takePending());
    mutex_.unlock();
    wake();
}

}
