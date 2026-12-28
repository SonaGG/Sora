#pragma once

#include "ByteReader.h"

namespace sora {

class PointerEncoding {
public:
    static constexpr uint8_t kOmitted = 0xFF;
    static constexpr uint8_t kFourSignedBytesFromTable = 0x3B;

    constexpr PointerEncoding() = default;
    constexpr explicit PointerEncoding(uint8_t code) : code_(code) {}

    uintptr_t read(ByteReader& reader) const {
        auto address = reinterpret_cast<uintptr_t>(reader.cursor());
        auto value = readValue(reader);
        if (!value) return 0;
        if ((code_ & kBaseMask) == kFromHere) value += address;
        return code_ & kIndirect ? *reinterpret_cast<const uintptr_t*>(value) : value;
    }

    uintptr_t readValue(ByteReader& reader) const;

private:
    static constexpr uint8_t kBaseMask = 0x70;
    static constexpr uint8_t kFromHere = 0x10;
    static constexpr uint8_t kIndirect = 0x80;

    uint8_t code_ = 0;
};

}
