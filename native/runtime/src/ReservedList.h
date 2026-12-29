#pragma once

#include "Object.h"
#include "Platform.h"

namespace sora {

template <typename T>
class ReservedList {
public:
    void initialize() {
        entries_ = static_cast<T*>(reserve(kReservedBytes));
        if (!entries_) fail("cannot reserve a collector list");
    }

    void push(T entry) {
        if (count_ == capacity_) grow();
        entries_[count_++] = entry;
    }

    T* append(size_t count) {
        while (capacity_ - count_ < count) grow();
        auto* result = entries_ + count_;
        __builtin_memset(result, 0, count * sizeof(T));
        count_ += count;
        return result;
    }

    T pop() { return count_ ? entries_[--count_] : T{}; }
    size_t size() const { return count_; }
    T& operator[](size_t index) { return entries_[index]; }
    void shrink(size_t count) { count_ = count; }
    void clear() { count_ = 0; }

private:
    static constexpr size_t kReservedBytes = size_t{256} << 20;
    static constexpr size_t kGrowthBytes = size_t{64} << 10;

    void grow() {
        auto* end = reinterpret_cast<uint8_t*>(entries_) + committed_;
        if (committed_ == kReservedBytes || !commit(end, kGrowthBytes)) fail("out of memory");
        committed_ += kGrowthBytes;
        capacity_ = committed_ / sizeof(T);
    }

    T* entries_;
    size_t count_;
    size_t capacity_;
    size_t committed_;
};

using ObjectList = ReservedList<Object*>;

}
