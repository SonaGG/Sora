#pragma once

#include <cstddef>
#include <cstdint>

#include "Platform.h"

namespace flint {

struct StackLocation {
    enum Kind : uint8_t { kRegister = 1, kDirect = 2, kIndirect = 3, kConstant = 4, kConstantIndex = 5 };

    uint8_t kind;
    uint8_t reserved0;
    uint16_t size;
    uint16_t dwarfRegister;
    uint16_t reserved1;
    int32_t offset;

    bool holdsReference() const { return kind == kRegister || kind == kIndirect; }
};

static_assert(sizeof(StackLocation) == 12);

struct StackRecord {
    const StackLocation* locations;
    uint32_t count;
};

class StackMapTable {
public:
    void load(ByteRange section);
    StackRecord find(uintptr_t returnAddress) const;

private:
    struct Entry {
        uintptr_t address;
        const uint8_t* record;
    };

    template <typename Visit>
    static void visitRecords(ByteRange section, Visit visit);
    void insert(uintptr_t address, const uint8_t* record);
    static size_t hash(uintptr_t address) { return static_cast<size_t>(address * 0x9E3779B97F4A7C15u >> 20); }

    Entry* entries_ = nullptr;
    size_t mask_ = 0;
};

}
