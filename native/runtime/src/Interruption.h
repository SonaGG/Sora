#pragma once

#include <cstdint>

namespace sora {

class Frame;

struct Interruption {
    uintptr_t anchorStack;
    uintptr_t anchorAddress;
    uint64_t state;
    const Frame* frame;
    const Interruption* previous;
};

}
