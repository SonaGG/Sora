#pragma once

#include <cstddef>
#include <cstdint>

namespace sora {

constexpr size_t kMaximumDecimalLength = 20;

inline uint8_t* writeDigits(uint64_t value, uint8_t* end) {
    do *--end = static_cast<uint8_t>('0' + value % 10);
    while (value /= 10);
    return end;
}

inline uint8_t* writeDecimal(int64_t value, uint8_t* end) {
    end = writeDigits(value < 0 ? 0 - static_cast<uint64_t>(value) : static_cast<uint64_t>(value), end);
    if (value < 0) *--end = '-';
    return end;
}

}
