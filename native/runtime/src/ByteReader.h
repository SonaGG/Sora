#pragma once

#include <cstddef>
#include <cstdint>

#include "VariableLength.h"

namespace sora {

class ByteReader {
public:
    explicit ByteReader(const uint8_t* cursor) : cursor_(cursor) {}

    uint64_t next() { return readUnsigned(cursor_); }
    int64_t nextSigned() { return readSigned(cursor_); }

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
