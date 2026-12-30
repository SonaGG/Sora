#pragma once

#include <cstddef>

#include "Pause.h"

namespace sora {

class YoungLog {
public:
    void add(const Pause& pause);
    void addAllocated(size_t bytes) { __atomic_fetch_add(&allocatedBytes_, static_cast<int64_t>(bytes), __ATOMIC_RELAXED); }
    void addSurviving(size_t bytes) { store(survivingBytes_, survivingBytes_ + static_cast<int64_t>(bytes)); }
    int64_t count() const { return load(count_); }
    int64_t totalPause() const { return load(totalPause_); }
    int64_t longestPause() const { return load(longestPause_); }
    int64_t allocatedBytes() const { return load(allocatedBytes_); }
    int64_t survivingBytes() const { return load(survivingBytes_); }

private:
    static int64_t load(const int64_t& value) { return __atomic_load_n(&value, __ATOMIC_RELAXED); }
    static void store(int64_t& target, int64_t value) { __atomic_store_n(&target, value, __ATOMIC_RELAXED); }

    int64_t count_;
    int64_t totalPause_;
    int64_t longestPause_;
    int64_t allocatedBytes_;
    int64_t survivingBytes_;
};

}
