#pragma once

#include <cstdint>

namespace sora {

class Mutex {
public:
    bool tryLock() {
        uint32_t expected = kFree;
        return __atomic_compare_exchange_n(&state_, &expected, kHeld, false, __ATOMIC_ACQUIRE, __ATOMIC_RELAXED);
    }

    void lock() {
        if (!tryLock()) lockSlowly();
    }

    void unlock() {
        if (__atomic_exchange_n(&state_, kFree, __ATOMIC_RELEASE) == kContended) wake();
    }

private:
    enum State : uint32_t { kFree, kHeld, kContended };

    void lockSlowly();
    void wake();

    uint32_t state_;
};

class MutexGuard {
public:
    explicit MutexGuard(Mutex& mutex) : mutex_(mutex) { mutex_.lock(); }
    ~MutexGuard() { mutex_.unlock(); }
    MutexGuard(const MutexGuard&) = delete;
    MutexGuard& operator=(const MutexGuard&) = delete;

private:
    Mutex& mutex_;
};

}
