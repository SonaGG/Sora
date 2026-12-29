#pragma once

#include <cstddef>
#include <cstdint>

#include "ByteReader.h"
#include "ImageAddress.h"
#include "Platform.h"
#include "ReservedList.h"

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
    const uint8_t* find(uintptr_t returnAddress);
    bool isLoaded() const { return isLoaded_; }

private:
    struct Function {
        uint32_t address;
        uint32_t records;
        uint32_t maps;
    };

    struct Entry {
        uint32_t address;
        uint32_t map;
    };

    static constexpr size_t kCachedEntries = 2048;

    void sort();
    const uint8_t* decode(uint32_t returnAddress);
    static size_t hash(uint32_t address) { return address * 0x9E3779B1u >> 21; }

    ReservedList<Function> functions_;
    bool isLoaded_;
    Entry cache_[kCachedEntries];
};

}
