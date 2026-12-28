#pragma once

#include <cstddef>
#include <cstdint>

namespace sora {

struct Chunk {
    Chunk* next;
    Chunk* nextWithHoles;
    uint8_t* top;
    size_t size;
    size_t freeBytes;
    size_t dirtyLines;

    static constexpr size_t kUnit = size_t{1} << 20;
    static constexpr size_t kHeaderSize = 64;

    uint8_t* begin() { return reinterpret_cast<uint8_t*>(this) + kHeaderSize; }
    uint8_t* end() { return reinterpret_cast<uint8_t*>(this) + size; }
};

}
