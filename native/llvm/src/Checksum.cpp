#include <array>

#include "llvm/ADT/ArrayRef.h"
#include "llvm/Support/CRC.h"

namespace llvm {

namespace {

constexpr auto kTable = [] {
    std::array<uint32_t, 256> table{};
    for (uint32_t index = 0; index < table.size(); ++index) {
        auto value = index;
        for (int bit = 0; bit < 8; ++bit) value = value >> 1 ^ (value & 1 ? 0xEDB88320 : 0);
        table[index] = value;
    }
    return table;
}();

uint32_t advance(uint32_t state, ArrayRef<uint8_t> data) {
    for (auto byte : data) state = kTable[(state ^ byte) & 0xFF] ^ state >> 8;
    return state;
}

}

uint32_t crc32(uint32_t checksum, ArrayRef<uint8_t> data) { return ~advance(~checksum, data); }

uint32_t crc32(ArrayRef<uint8_t> data) { return crc32(0, data); }

void JamCRC::update(ArrayRef<uint8_t> data) { CRC = advance(CRC, data); }

}
