#pragma once

#include <cstdint>

namespace sora {

inline uint64_t readUnsigned(const uint8_t*& cursor) {
    uint64_t value = *cursor++;
    if (value < 0x80) return value;
    value &= 0x7F;
    for (unsigned shift = 7;; shift += 7) {
        uint64_t byte = *cursor++;
        value |= (byte & 0x7F) << shift;
        if (byte < 0x80) return value;
    }
}

inline int64_t readSigned(const uint8_t*& cursor) {
    uint64_t value = 0;
    unsigned shift = 0;
    uint8_t byte;
    do {
        byte = *cursor++;
        value |= static_cast<uint64_t>(byte & 0x7F) << shift;
        shift += 7;
    } while (byte & 0x80);
    if (shift < 64 && byte & 0x40) value |= ~uint64_t{0} << shift;
    return static_cast<int64_t>(value);
}

}
