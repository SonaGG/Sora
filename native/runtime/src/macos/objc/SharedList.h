#pragma once

#include "Mutex.h"
#include "Platform.h"

namespace sora {

template <typename T>
class SharedList {
public:
    size_t push(T entry) {
        auto index = __atomic_fetch_add(&count_, 1, __ATOMIC_RELAXED);
        if (index >= __atomic_load_n(&capacity_, __ATOMIC_ACQUIRE)) growBeyond(index);
        entries_[index] = entry;
        return index;
    }

    size_t size() const { return count_; }
    T& operator[](size_t index) { return entries_[index]; }
    void shrink(size_t count) { count_ = count; }

private:
    static constexpr size_t kReservedBytes = size_t{256} << 20;
    static constexpr size_t kGrowthBytes = size_t{64} << 10;

    void growBeyond(size_t index) {
        MutexGuard guard(mutex_);
        if (!entries_) entries_ = static_cast<T*>(reserve(kReservedBytes));
        if (!entries_) fail("cannot reserve a collector list");
        while (capacity_ <= index) {
            auto committed = capacity_ * sizeof(T);
            if (committed == kReservedBytes || !commit(reinterpret_cast<uint8_t*>(entries_) + committed, kGrowthBytes)) fail("out of memory");
            __atomic_store_n(&capacity_, (committed + kGrowthBytes) / sizeof(T), __ATOMIC_RELEASE);
        }
    }

    Mutex mutex_;
    T* entries_;
    size_t count_;
    size_t capacity_;
};

}
