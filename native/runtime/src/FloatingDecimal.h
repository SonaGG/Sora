#pragma once

#include <cstdint>

namespace sora {

struct FloatingDecimal {
    uint64_t digits;
    int exponent;

    static FloatingDecimal shortest(uint64_t mantissa, int exponent, bool isPowerOfTwo, bool isDouble);
};

}
