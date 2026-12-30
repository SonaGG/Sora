#include "Nursery.h"

#include "Heap.h"
#include "Thread.h"

namespace sora {

void Nursery::initialize(uint8_t* memory) {
    memory_ = memory;
    resize(1);
    if (!size_) fail("cannot reserve the heap");
    holes_.initialize();
    selectRegion(memory);
}

bool Nursery::refill(size_t size) {
    auto& thread = sora_thread;
    uint8_t* begin;
    uint8_t* end;
    if (!extend(size, begin, end)) return false;
    __builtin_memset(begin, 0, static_cast<size_t>(end - begin));
    heap.youngLog().addAllocated(thread.takeUncounted());
    if (begin != thread.bufferEnd) thread.top = thread.counted = begin;
    thread.bufferEnd = end;
    return true;
}

bool Nursery::extend(size_t size, uint8_t*& begin, uint8_t*& end) {
    MutexGuard guard(mutex_);
    do {
        auto& thread = sora_thread;
        size_t kept = cursor_ == thread.bufferEnd ? static_cast<size_t>(thread.bufferEnd - thread.top) : 0;
        size_t missing = size - kept;
        size_t available = static_cast<size_t>(regionEnd_ - cursor_);
        if (missing > available) continue;
        size_t growth = missing > kLocalBufferSize ? missing : kLocalBufferSize;
        begin = cursor_;
        cursor_ += growth < available ? growth : missing;
        end = cursor_;
        return true;
    } while (skipHole());
    return false;
}

void Nursery::adapt(size_t survivingBytes, int64_t pause) {
    if (survivingBytes * kCrowdedShare > size_ && pause <= kShortPause) {
        excesses_ = 0;
        if (size_ < kLargestGrowth) wanted_ = size_ * 2 < kLargestGrowth ? size_ * 2 : kLargestGrowth;
    } else if (survivingBytes * kIdleShare >= size_ && pause <= kLongPause) {
        excesses_ = 0;
    } else if (++excesses_ == kPatience) {
        excesses_ = 0;
        wanted_ = size_ / 2;
    }
}

void Nursery::resize(size_t threads) {
    size_t minimum = __atomic_load_n(&minimum_, __ATOMIC_RELAXED);
    size_t least = wanted_ > minimum ? wanted_ : minimum;
    size_t size = threads * kShare > least ? threads * kShare : least;
    size = size < kReservation ? (size + kShare - 1) & ~(kShare - 1) : kReservation;
    if (size > committed_) {
        if (!commit(memory_ + committed_, size - committed_)) return;
        committed_ = size;
    } else if (size < size_ && !holes_.size()) {
        decommit(memory_ + size, committed_ - size);
        committed_ = size;
    }
    size_ = size;
}

void Nursery::selectRegion(uint8_t* start) {
    region_ = start;
    for (auto isMoved = true; isMoved;) {
        isMoved = false;
        regionEnd_ = memory_ + size_;
        for (size_t index = 0; index < holes_.size(); ++index) {
            auto hole = holes_[index];
            if (hole.begin < region_) continue;
            if (hole.begin == region_) {
                region_ = hole.end;
                isMoved = true;
            } else if (hole.begin < regionEnd_) {
                regionEnd_ = hole.begin;
            }
        }
    }
    cursor_ = region_;
}

bool Nursery::skipHole() {
    if (regionEnd_ == memory_ + size_) return false;
    selectRegion(regionEnd_);
    return true;
}

void Nursery::poison() {
    auto* end = cursor_;
    selectRegion(memory_);
    while (region_ < end) {
        auto* limit = regionEnd_ < end ? regionEnd_ : end;
        __builtin_memset(region_, kPoison, static_cast<size_t>(limit - region_));
        if (!skipHole()) return;
    }
}

}
