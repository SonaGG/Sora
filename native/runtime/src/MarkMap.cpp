#include "MarkMap.h"

#include "Platform.h"

namespace sora {

void MarkMap::initialize(const uint8_t* base, size_t size) {
    base_ = base;
    bits_ = static_cast<uint64_t*>(reserveLow(size / kBytesPerMarkByte + size / kLineSize, kAddressLimit));
    if (!bits_) fail("cannot reserve the mark table");
    lines_ = reinterpret_cast<uint8_t*>(bits_) + size / kBytesPerMarkByte;
}

void MarkMap::cover(const void* begin, size_t size) {
    size_t offset = offsetOf(begin);
    auto* marks = reinterpret_cast<uint8_t*>(bits_) + offset / kBytesPerMarkByte;
    if (!commit(marks, size / kBytesPerMarkByte) || !commit(lines_ + offset / kLineSize, size / kLineSize)) fail("out of memory");
}

void MarkMap::clear(const void* begin, size_t size) {
    size_t offset = offsetOf(begin);
    __builtin_memset(reinterpret_cast<uint8_t*>(bits_) + offset / kBytesPerMarkByte, 0, size / kBytesPerMarkByte);
    __builtin_memset(lines_ + offset / kLineSize, 0, size / kLineSize);
}

}
