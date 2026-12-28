#pragma once

#include <cstddef>
#include <cstdint>

namespace sora {

constexpr char16_t kReplacementCharacter = 0xFFFD;
constexpr char16_t kLastNarrow = 0xFF;

inline bool isHighSurrogate(uint32_t unit) { return (unit & 0xFC00) == 0xD800; }
inline bool isLowSurrogate(uint32_t unit) { return (unit & 0xFC00) == 0xDC00; }

void widen(const uint8_t* source, char16_t* target, size_t count);
void narrow(const char16_t* source, uint8_t* target, size_t count);
bool fitsNarrow(const char16_t* units, size_t count);
size_t asciiPrefix(const uint8_t* bytes, size_t count);

}
