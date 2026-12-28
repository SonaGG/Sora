#include "FloatingDecimal.h"

#include "PowersOfTen.h"

namespace sora {

namespace {

constexpr int kFirstOpenExponent = -59;
constexpr int kOpenDoubleLimit = 6;
constexpr int kOpenFloatLimit = 35;

uint64_t multiplyToOdd(Wide power, uint64_t factor) {
    auto low = static_cast<Wide>(static_cast<uint64_t>(power)) * factor;
    auto high = static_cast<Wide>(static_cast<uint64_t>(power >> 64)) * factor + static_cast<uint64_t>(low >> 64);
    return static_cast<uint64_t>(high >> 64) | (static_cast<uint64_t>(high) > 1);
}

uint64_t withoutTrailingZeros(uint64_t digits, int& exponent) {
    constexpr uint64_t inverseOfFive = 0xCCCCCCCCCCCCCCCD;
    for (;;) {
        auto quotient = __builtin_rotateright64(digits * inverseOfFive, 1);
        if (quotient > UINT64_MAX / 10) return digits;
        digits = quotient;
        ++exponent;
    }
}

}

FloatingDecimal FloatingDecimal::shortest(uint64_t mantissa, int exponent, bool isPowerOfTwo, bool isDouble) {
    bool isOpen = exponent >= kFirstOpenExponent + isPowerOfTwo && exponent < (isDouble ? kOpenDoubleLimit : kOpenFloatLimit);
    unsigned lowerDistance = isPowerOfTwo && (isOpen || !isDouble) ? 1 : 2;
    unsigned upperDistance = isPowerOfTwo && isOpen ? 1 : 2;
    int scale = lowerDistance == upperDistance ? floorLog10PowerOfTwo(exponent - (upperDistance == 1)) : floorLog10ThreeQuarters(exponent);
    int shift = exponent + floorLog2PowerOfTen(-scale) + 1;
    auto power = powerOfTen(-scale) + kPowerErrorLimit;
    auto lower = multiplyToOdd(power, (4 * mantissa - lowerDistance) << shift) - !isOpen;
    auto center = multiplyToOdd(power, (4 * mantissa) << shift);
    auto upper = multiplyToOdd(power, (4 * mantissa + upperDistance) << shift) + !isOpen;
    auto digits = center / 4;
    auto tens = digits / 10;
    if (lower < 40 * tens || 40 * tens + 40 < upper) {
        ++scale;
        digits = tens + (lower >= 40 * tens);
    } else {
        bool canRoundDown = lower < 4 * digits;
        bool canRoundUp = 4 * digits + 4 < upper;
        digits += canRoundDown && canRoundUp ? center >= 4 * digits + 2 : canRoundUp;
    }
    digits = withoutTrailingZeros(digits, scale);
    return {digits, scale};
}

}
