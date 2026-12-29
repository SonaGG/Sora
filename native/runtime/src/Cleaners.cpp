#include "Cleaners.h"

#include "Heap.h"
#include "JobPool.h"
#include "KotlinCalls.h"
#include "Outside.h"
#include "Threading.h"

namespace sora {

void Cleaners::add(Object* cleaner) {
    MutexGuard guard(mutex_);
    if (!isStarted_) {
        isStarted_ = true;
        heap.afterMarking(Heap::kCleaners, update);
        young_.initialize();
        old_.initialize();
        collected_.initialize();
        if (!startThread(run, this)) fail("cannot start a thread");
    }
    young_.push(cleaner);
}

void Cleaners::update(Heap& heap) {
    auto& cleaners = heap.cleaners();
    if (heap.examinesOld()) cleaners.updateOld(heap);
    cleaners.updateYoung(heap);
    cleaners.startCollected();
}

void Cleaners::updateYoung(Heap& heap) {
    for (size_t index = 0; index < young_.size(); ++index) {
        if (auto* cleaner = heap.survivor(young_[index])) old_.push(cleaner);
        else collect(young_[index]);
    }
    young_.clear();
}

void Cleaners::updateOld(Heap& heap) {
    size_t count = 0;
    for (size_t index = 0; index < old_.size(); ++index) {
        if (auto* cleaner = heap.survivor(old_[index])) old_[count++] = cleaner;
        else collect(old_[index]);
    }
    old_.shrink(count);
}

void Cleaners::startCollected() {
    if (!fresh_) return;
    __atomic_fetch_add(&pending_, fresh_, __ATOMIC_RELEASE);
    fresh_ = 0;
    __atomic_fetch_add(&signal_, 1, __ATOMIC_RELEASE);
    wakeAll(&signal_);
}

void Cleaners::run(void* argument) {
    auto& cleaners = *static_cast<Cleaners*>(argument);
    world.attach();
    __atomic_store_n(&cleaners.runner_, &sora_thread, __ATOMIC_RELAXED);
    for (;;) {
        auto signal = __atomic_load_n(&cleaners.signal_, __ATOMIC_ACQUIRE);
        cleaners.mutex_.lock();
        auto* action = cleaners.collected_.pop();
        cleaners.mutex_.unlock();
        if (!action) {
            outside([&] { waitWhileEqual(&cleaners.signal_, signal, kForever); });
            continue;
        }
        JobPool pool;
        if (auto* failure = sora_run_cleaner(action)) Kotlin_processUnhandledException(failure);
        if (!__atomic_sub_fetch(&cleaners.pending_, 1, __ATOMIC_RELEASE)) wakeAll(&cleaners.pending_);
    }
}

void Cleaners::awaitCompletion() {
    if (__atomic_load_n(&runner_, __ATOMIC_RELAXED) == &sora_thread) return;
    outside([this] {
        while (auto pending = __atomic_load_n(&pending_, __ATOMIC_ACQUIRE)) waitWhileEqual(&pending_, pending, kForever);
    });
}

}

extern "C" void sora_register_cleaner(sora::Object* cleaner) { sora::heap.cleaners().add(cleaner); }
