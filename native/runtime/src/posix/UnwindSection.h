#pragma once

#include <cstddef>
#include <cstdint>

namespace sora {

struct UnwindSection {
    uintptr_t begin;
    uintptr_t end;
    const uint8_t* index;

    bool contains(uintptr_t address) const { return address - begin < end - begin; }
    const uint8_t* find(uintptr_t address) const;

    static UnwindSection ofProgram();
    static UnwindSection ofLibrary(uintptr_t address);
};

}
