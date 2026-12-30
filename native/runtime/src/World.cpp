#include "World.h"

#include "Heap.h"
#include "Outside.h"
#include "Threading.h"

uint32_t sora_stop_requested;

namespace sora {

World world;

namespace {

enum Stop : uint32_t { kNone, kStopping, kAwaited };

constexpr uint32_t kSpins = 256;

bool isStopping() { return __atomic_load_n(&sora_stop_requested, __ATOMIC_ACQUIRE); }

void awaitResumption() {
    while (isStopping()) {
        uint32_t expected = kStopping;
        auto isMarked = __atomic_compare_exchange_n(&sora_stop_requested, &expected, kAwaited, false, __ATOMIC_ACQ_REL, __ATOMIC_ACQUIRE);
        if (isMarked || expected == kAwaited) waitWhileEqual(&sora_stop_requested, kAwaited, kForever);
    }
}

}

void World::lockWhileRunning() {
    for (;;) {
        registry_.lock();
        if (!isStopping()) return;
        registry_.unlock();
        awaitResumption();
    }
}

void World::attach() {
    auto& self = sora_thread;
    if (self.state != Thread::kDetached) return;
    lockWhileRunning();
    self.next = threads_;
    threads_ = &self;
    self.identity = lastIdentity_ += 4;
    self.setState(Thread::kRunning);
    registry_.unlock();
}

void World::detach() {
    auto& self = sora_thread;
    if (self.state == Thread::kDetached) return;
    if (self.beforeDetach) self.beforeDetach();
    self.beforeDetach = nullptr;
    self.anchorStack = 0;
    self.locals = nullptr;
    leave();
    lockWhileRunning();
    auto** link = &threads_;
    while (*link != &self) link = &(*link)->next;
    *link = self.next;
    heap.youngLog().addAllocated(self.takeUncounted());
    self.resetBuffers();
    self.setState(Thread::kDetached);
    registry_.unlock();
}

bool World::stop() {
    registry_.lock();
    if (isStopping()) {
        registry_.unlock();
        poll();
        return false;
    }
    __atomic_store_n(&sora_stop_requested, kStopping, __ATOMIC_SEQ_CST);
    registry_.unlock();
    if (!isAlone()) awaitThreads();
    return true;
}

void World::awaitThreads() {
    synchronizeProcessors();
    visitThreads([](Thread& thread) {
        if (&thread != &sora_thread) __atomic_store_n(&thread.limit, nullptr, __ATOMIC_RELAXED);
    });
    visitThreads([](Thread& thread) {
        if (&thread == &sora_thread) return;
        for (uint32_t spin = 0; thread.isRunning(); ++spin) {
            if (spin < kSpins) pauseProcessor();
            else yieldProcessor();
        }
    });
}

void World::resume() {
    visitThreads([](Thread& thread) { thread.limit = thread.bufferEnd; });
    if (__atomic_exchange_n(&sora_stop_requested, kNone, __ATOMIC_SEQ_CST) == kAwaited) wakeAll(&sora_stop_requested);
}

void World::poll() { outside(awaitResumption); }

void World::enter() {
    for (;;) {
        sora_thread.setState(Thread::kRunning);
        __atomic_signal_fence(__ATOMIC_SEQ_CST);
        if (!isStopping()) return;
        leave();
        awaitResumption();
    }
}

}
