#pragma once

#include <cstddef>
#include <cstdint>

namespace sora {

class ByteReader {
public:
    explicit ByteReader(const uint8_t* cursor) : cursor_(cursor) {}

    uint64_t next() {
        uint64_t value = *cursor_++;
        if (value < 0x80) return value;
        value &= 0x7F;
        for (unsigned shift = 7;; shift += 7) {
            uint64_t byte = *cursor_++;
            value |= (byte & 0x7F) << shift;
            if (byte < 0x80) return value;
        }
    }

    int64_t nextSigned() {
        uint64_t value = 0;
        unsigned shift = 0;
        uint8_t byte;
        do {
            byte = *cursor_++;
            value |= static_cast<uint64_t>(byte & 0x7F) << shift;
            shift += 7;
        } while (byte & 0x80);
        if (shift < 64 && byte & 0x40) value |= ~uint64_t{0} << shift;
        return static_cast<int64_t>(value);
    }

    template <typename T>
    T take() {
        T value;
        __builtin_memcpy(&value, cursor_, sizeof(T));
        cursor_ += sizeof(T);
        return value;
    }

    void skip(size_t count) { cursor_ += count; }
    const uint8_t* cursor() const { return cursor_; }

private:
    const uint8_t* cursor_;
};

}
