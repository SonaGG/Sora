#pragma once

#include <cstddef>
#include <cstdint>

#include "UnwindEntry.h"

namespace sora {

struct UnwindSection {
    uintptr_t begin;
    uintptr_t end;
    const uint8_t* index;
#ifdef __APPLE__
    const uint8_t* descriptions;
#endif

    bool contains(uintptr_t address) const { return address - begin < end - begin; }
    UnwindEntry find(uintptr_t address) const;

    static UnwindSection ofProgram();
    static UnwindSection ofLibrary(uintptr_t address);
};

}
