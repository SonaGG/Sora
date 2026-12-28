#include "Nursery.h"

#include "Thread.h"

namespace sora {

void Nursery::initialize(uint8_t* memory) {
    memory_ = memory;
    holes_.initialize();
    selectRegion(memory);
}

bool Nursery::refill(size_t size) {
    auto& thread = sora_thread;
    uint8_t* begin;
    uint8_t* end;
    if (!extend(size, begin, end)) return false;
    __builtin_memset(begin, 0, static_cast<size_t>(end - begin));
    if (begin != thread.bufferEnd) thread.top = begin;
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

void Nursery::clear(bool poisons) {
    if (poisons) poison();
    selectRegion(memory_);
}

void Nursery::selectRegion(uint8_t* start) {
    region_ = start;
    for (auto isMoved = true; isMoved;) {
        isMoved = false;
        regionEnd_ = memory_ + kSize;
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
    if (regionEnd_ == memory_ + kSize) return false;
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
