#pragma once

#include "Mutex.h"
#include "ReservedList.h"
#include "TraceRange.h"

namespace sora {

class TraceQueue {
public:
    void initialize() { ranges_.initialize(); }
    void begin();
    uint32_t round() const { return round_; }
    bool isShared() const { return isShared_; }
    size_t shareSize() const { return __atomic_load_n(&shareSize_, __ATOMIC_RELAXED); }
    [[gnu::noinline]] void push(const TraceRange& range);
    bool share(const TraceRange& range);
    bool join(uint32_t& round);
    bool take(TraceRange& range, uint32_t round);

private:
    static constexpr size_t kAloneShareSize = size_t{64} << 10;
    static constexpr size_t kHungryShareSize = size_t{2} << 10;
    static constexpr int kSpins = 2000;

    void updateShareSize();
    void await(uint32_t signal);
    void finish();

    Mutex mutex_;
    ReservedList<TraceRange> ranges_;
    size_t shareSize_;
    uint32_t tracers_;
    uint32_t waiting_;
    uint32_t round_;
    uint32_t signal_;
    bool isShared_;
};

}
