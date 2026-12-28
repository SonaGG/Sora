#include "TraceQueue.h"

#include "Threading.h"

namespace sora {

void TraceQueue::begin() {
    MutexGuard guard(mutex_);
    tracers_ = 1;
    waiting_ = 0;
    isShared_ = false;
    updateShareSize();
}

void TraceQueue::push(const TraceRange& range) {
    mutex_.lock();
    ranges_.push(range);
    auto isAwaited = waiting_ != 0;
    if (isAwaited) __atomic_fetch_add(&signal_, 1, __ATOMIC_RELEASE);
    updateShareSize();
    mutex_.unlock();
    if (isAwaited) wakeAll(&signal_);
}

bool TraceQueue::share(const TraceRange& range) {
    auto isFirst = !isShared_;
    isShared_ = true;
    push(range);
    return isFirst;
}

bool TraceQueue::join(uint32_t& round) {
    MutexGuard guard(mutex_);
    if (!isShared_ || !tracers_) return false;
    round = round_;
    ++tracers_;
    return true;
}

bool TraceQueue::take(TraceRange& range, uint32_t round) {
    mutex_.lock();
    ++waiting_;
    while (round_ == round) {
        if (ranges_.size()) {
            range = ranges_.pop();
            --waiting_;
            updateShareSize();
            mutex_.unlock();
            return true;
        }
        if (waiting_ == tracers_) {
            finish();
            return false;
        }
        updateShareSize();
        auto signal = __atomic_load_n(&signal_, __ATOMIC_RELAXED);
        mutex_.unlock();
        await(signal);
        mutex_.lock();
    }
    mutex_.unlock();
    return false;
}

void TraceQueue::finish() {
    auto isAwaited = tracers_ > 1;
    tracers_ = 0;
    ++round_;
    __atomic_fetch_add(&signal_, 1, __ATOMIC_RELEASE);
    mutex_.unlock();
    if (isAwaited) wakeAll(&signal_);
}

void TraceQueue::await(uint32_t signal) {
    for (int spin = 0; spin < kSpins; ++spin) {
        if (__atomic_load_n(&signal_, __ATOMIC_ACQUIRE) != signal) return;
        pauseProcessor();
    }
    waitWhileEqual(&signal_, signal, kForever);
}

void TraceQueue::updateShareSize() {
    size_t size = waiting_ > ranges_.size() ? kHungryShareSize : isShared_ ? SIZE_MAX : kAloneShareSize;
    __atomic_store_n(&shareSize_, size, __ATOMIC_RELAXED);
}

}
