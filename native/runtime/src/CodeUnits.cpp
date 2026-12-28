#include "CodeUnits.h"

#include "Vector.h"

namespace sora {

namespace {

using HalfBytes = uint8_t __attribute__((vector_size(8)));

constexpr uint64_t kHighBits = 0x8080808080808080;

}

void widen(const uint8_t* source, char16_t* target, size_t count) {
    size_t index = 0;
    for (; index + 8 <= count; index += 8) store(target + index, __builtin_convertvector(load<HalfBytes>(source + index), Units));
    for (; index < count; ++index) target[index] = source[index];
}

void narrow(const char16_t* source, uint8_t* target, size_t count) {
    size_t index = 0;
    for (; index + 8 <= count; index += 8) store(target + index, __builtin_convertvector(load<Units>(source + index), HalfBytes));
    for (; index < count; ++index) target[index] = static_cast<uint8_t>(source[index]);
}

bool fitsNarrow(const char16_t* units, size_t count) {
    size_t index = 0;
    for (; index + 8 <= count; index += 8) {
        auto high = reinterpret_cast<Words>(load<Units>(units + index) >> 8);
        if (high[0] | high[1]) return false;
    }
    for (; index < count; ++index) {
        if (units[index] > kLastNarrow) return false;
    }
    return true;
}

size_t asciiPrefix(const uint8_t* bytes, size_t count) {
    size_t index = 0;
    for (; index + 8 <= count; index += 8) {
        auto high = load<uint64_t>(bytes + index) & kHighBits;
        if (high) return index + static_cast<size_t>(__builtin_ctzll(high)) / 8;
    }
    while (index < count && bytes[index] < 0x80) ++index;
    return index;
}

}
