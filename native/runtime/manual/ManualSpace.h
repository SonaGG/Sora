#pragma once

#include "Mutex.h"
#include "Platform.h"

namespace sora {

class ManualSpace {
public:
    void initialize(uint8_t* begin, uint8_t* end) {
        cursor_ = committed_ = begin;
        end_ = end;
    }

    uint8_t* take(size_t size) {
        MutexGuard guard(mutex_);
        if (size > static_cast<size_t>(end_ - cursor_)) fail("out of memory");
        auto* result = cursor_;
        cursor_ += size;
        if (cursor_ > committed_) grow();
        return result;
    }

private:
    static constexpr size_t kGrowth = size_t{1} << 20;

    void grow() {
        size_t missing = static_cast<size_t>(cursor_ - committed_);
        size_t size = (missing + kGrowth - 1) & ~(kGrowth - 1);
        size_t available = static_cast<size_t>(end_ - committed_);
        if (size > available) size = available;
        if (!commit(committed_, size)) fail("out of memory");
        committed_ += size;
    }

    Mutex mutex_;
    uint8_t* cursor_;
    uint8_t* committed_;
    uint8_t* end_;
};

}
