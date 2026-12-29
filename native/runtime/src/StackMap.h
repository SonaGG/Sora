#pragma once

#include <cstddef>
#include <cstdint>

#include "ByteReader.h"
#include "ImageAddress.h"
#include "Platform.h"

namespace sora {

#ifdef __aarch64__
constexpr uint16_t kStackPointer = 31;
#else
constexpr uint16_t kStackPointer = 7;
#endif

struct StackSlot {
    int32_t offset;
    uint16_t dwarfRegister;
    bool isRegister;
};

class StackMapReader : public ByteReader {
public:
    using ByteReader::ByteReader;

    StackSlot slot();
};

class StackMapTable {
public:
    void load(ByteRange section);
    const uint8_t* find(uintptr_t returnAddress) const;
    bool isLoaded() const { return entries_; }

private:
    struct Entry {
        uint32_t address;
        uint32_t map;
    };

    void insert(uintptr_t address, const uint8_t* map);
    static size_t hash(uintptr_t address) { return static_cast<size_t>(address * 0x9E3779B97F4A7C15u >> 32); }

    Entry* entries_;
    size_t mask_;
};

}
