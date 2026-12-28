#include "Outside.h"
#include "Platform.h"
#include "Threading.h"

namespace sora {

struct Monitor {
    Mutex mutex;
    uint32_t sequence;

    void signal() { __atomic_fetch_add(&sequence, 1, __ATOMIC_RELEASE); }
};

}

extern "C" {

sora::Monitor* Kotlin_Monitor_allocate(sora::Object*) {
    sora::prepareSynchronization();
    auto* monitor = static_cast<sora::Monitor*>(sora::allocateNative(sizeof(sora::Monitor)));
    *monitor = {};
    return monitor;
}

void Kotlin_Monitor_destroy(sora::Monitor* monitor) { sora::freeNative(monitor); }

void Kotlin_Monitor_enter(sora::Monitor* monitor) {
    if (monitor->mutex.tryLock()) return;
    sora::outside([monitor] { monitor->mutex.lock(); });
}

void Kotlin_Monitor_leave(sora::Monitor* monitor) { monitor->mutex.unlock(); }

void Kotlin_Monitor_wait(sora::Monitor* monitor, int64_t milliseconds) {
    auto sequence = __atomic_load_n(&monitor->sequence, __ATOMIC_ACQUIRE);
    auto timeout = milliseconds ? sora::nanosecondsOf(milliseconds, 1'000'000) : sora::kForever;
    sora::outside([=] {
        monitor->mutex.unlock();
        sora::waitWhileEqual(&monitor->sequence, sequence, timeout);
        monitor->mutex.lock();
    });
}

void Kotlin_Monitor_notify(sora::Monitor* monitor) {
    monitor->signal();
    sora::wakeOne(&monitor->sequence);
}

void Kotlin_Monitor_notifyAll(sora::Monitor* monitor) {
    monitor->signal();
    sora::wakeAll(&monitor->sequence);
}

}
