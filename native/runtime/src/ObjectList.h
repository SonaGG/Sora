#pragma once

#include "Object.h"
#include "Platform.h"

namespace sora {

class ObjectList {
public:
    void initialize() {
        entries_ = static_cast<Object**>(reserveLow(kReservedBytes, kAddressLimit));
        if (!entries_) fail("cannot reserve a collector list");
    }

    void push(Object* object) {
        if (count_ == capacity_) grow();
        entries_[count_++] = object;
    }

    Object* pop() { return count_ ? entries_[--count_] : nullptr; }
    size_t size() const { return count_; }
    Object* operator[](size_t index) const { return entries_[index]; }
    void clear() { count_ = 0; }

private:
    static constexpr size_t kReservedBytes = size_t{256} << 20;
    static constexpr size_t kGrowthBytes = size_t{64} << 10;

    void grow() {
        auto* end = reinterpret_cast<uint8_t*>(entries_ + capacity_);
        if ((capacity_ * sizeof(Object*)) == kReservedBytes || !commit(end, kGrowthBytes)) fail("out of memory");
        capacity_ += kGrowthBytes / sizeof(Object*);
    }

    Object** entries_;
    size_t count_;
    size_t capacity_;
};

}
