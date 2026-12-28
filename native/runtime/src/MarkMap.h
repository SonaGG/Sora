#pragma once

#include "Object.h"

namespace sora {

class MarkMap {
public:
    static constexpr size_t kLineSize = 256;

    void initialize(const uint8_t* base, size_t size);
    void cover(const void* begin, size_t size);
    void clear(const void* begin, size_t size);
    uint8_t* linesOf(const void* address) { return lines_ + offsetOf(address) / kLineSize; }

    bool isMarked(const void* address) const {
        size_t index = offsetOf(address) / kObjectAlignment;
        return __atomic_load_n(&bits_[index / 64], __ATOMIC_RELAXED) >> index % 64 & 1;
    }

    bool mark(const void* address) {
        size_t index = offsetOf(address) / kObjectAlignment;
        auto bit = uint64_t{1} << index % 64;
        return !(__atomic_load_n(&bits_[index / 64], __ATOMIC_RELAXED) & bit) && !(__atomic_fetch_or(&bits_[index / 64], bit, __ATOMIC_RELAXED) & bit);
    }

    void markLines(const void* address, size_t size) {
        size_t offset = offsetOf(address);
        for (size_t line = offset / kLineSize; line <= (offset + size - 1) / kLineSize; ++line) __atomic_store_n(&lines_[line], 1, __ATOMIC_RELAXED);
    }

private:
    static constexpr size_t kBytesPerMarkByte = kObjectAlignment * 8;

    size_t offsetOf(const void* address) const { return static_cast<size_t>(static_cast<const uint8_t*>(address) - base_); }

    const uint8_t* base_;
    uint64_t* bits_;
    uint8_t* lines_;
};

}
