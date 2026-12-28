#pragma once

#include "PointerEncoding.h"

namespace sora {

struct CommonDescription {
    const uint8_t* address;
    const uint8_t* instructions;
    const uint8_t* end;
    uint64_t codeAlignment;
    int64_t dataAlignment;
    uint64_t returnRegister;
    uintptr_t personality;
    PointerEncoding pointers;
    PointerEncoding table;
    bool hasTable;
    bool hasExtraData;

    void read(const uint8_t* entry);
};

struct FrameDescription {
    const uint8_t* instructions;
    const uint8_t* end;
    uintptr_t function;
    uintptr_t table;

    bool read(const uint8_t* entry, uintptr_t address, CommonDescription& common);
};

}
