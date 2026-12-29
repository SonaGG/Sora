#pragma once

#include "UnwindRow.h"

namespace sora {

#ifdef __APPLE__
constexpr bool kHasCompactEntries = true;
#else
constexpr bool kHasCompactEntries = false;
#endif

struct UnwindEntry {
    const uint8_t* description;
    uintptr_t function;
    uint32_t encoding;

    bool isCompact() const { return kHasCompactEntries && !description; }
    UnwindRow compactRow() const;
};

}
