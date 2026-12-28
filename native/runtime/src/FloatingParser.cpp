#include "BigNumber.h"
#include "PowersOfTen.h"
#include "String.h"

namespace sora {

namespace {

constexpr size_t kFastDigits = 19;
constexpr size_t kSignificantDigits = 800;
constexpr int kLargestExponent = 310;
constexpr int kSmallestExponent = -326;

struct FloatingFormat {
    int precision;
    int smallestExponent;
    uint64_t infinity;

    uint64_t round(Wide significand, int exponent) const;
    bool isAboveMidpoint(uint64_t bits, const uint8_t* digits, size_t count, int exponent) const;
    uint64_t parse(const uint8_t* digits, size_t count, int exponent) const;
};

constexpr FloatingFormat kDouble = {53, -1074, 0x7FF0000000000000};
constexpr FloatingFormat kFloat = {24, -149, 0x7F800000};

int leadingZeros(Wide value) { return __builtin_clzll(static_cast<uint64_t>(value >> 64)); }

uint64_t FloatingFormat::round(Wide significand, int exponent) const {
    auto shift = leadingZeros(significand);
    significand <<= shift;
    exponent -= shift;
    int target = exponent + 128 - precision;
    if (target < smallestExponent) target = smallestExponent;
    int dropped = target - exponent;
    if (dropped > 128) return 0;
    auto half = Wide{1} << (dropped - 1);
    auto rest = significand & (half - 1 + half);
    auto kept = dropped == 128 ? 0 : static_cast<uint64_t>(significand >> dropped);
    kept += rest > half || (rest == half && (kept & 1));
    auto bits = (static_cast<uint64_t>(target - smallestExponent) << (precision - 1)) + kept;
    return bits < infinity ? bits : infinity;
}

bool FloatingFormat::isAboveMidpoint(uint64_t bits, const uint8_t* digits, size_t count, int exponent) const {
    auto hiddenBit = uint64_t{1} << (precision - 1);
    auto biased = static_cast<int>(bits >> (precision - 1));
    auto mantissa = bits & (hiddenBit - 1);
    if (biased) {
        mantissa |= hiddenBit;
        --biased;
    }
    BigNumber midpoint(2 * mantissa + 1);
    BigNumber decimal(0);
    bool isTruncated = count > kSignificantDigits;
    if (isTruncated) {
        exponent += static_cast<int>(count - kSignificantDigits);
        count = kSignificantDigits;
    }
    for (size_t index = 0; index < count; ++index) decimal.multiplyAdd(10, static_cast<uint64_t>(digits[index] - '0'));
    if (exponent < 0) midpoint.multiplyByPowerOfFive(-exponent);
    else decimal.multiplyByPowerOfFive(exponent);
    int distance = biased + smallestExponent - 1 - exponent;
    if (distance > 0) midpoint.shiftLeft(static_cast<size_t>(distance));
    else decimal.shiftLeft(static_cast<size_t>(-distance));
    int order = decimal.compare(midpoint);
    return order > 0 || (order == 0 && (isTruncated || (bits & 1)));
}

uint64_t FloatingFormat::parse(const uint8_t* digits, size_t count, int exponent) const {
    while (count && *digits == '0') {
        ++digits;
        --count;
    }
    if (!count) return 0;
    auto magnitude = static_cast<int64_t>(exponent) + static_cast<int64_t>(count);
    if (magnitude > kLargestExponent) return infinity;
    if (magnitude < kSmallestExponent) return 0;
    size_t used = count < kFastDigits ? count : kFastDigits;
    uint64_t leading = 0;
    for (size_t index = 0; index < used; ++index) leading = leading * 10 + static_cast<uint64_t>(digits[index] - '0');
    int scale = exponent + static_cast<int>(count - used);
    int shift = __builtin_clzll(leading);
    leading <<= shift;
    auto power = powerOfTen(scale);
    auto high = static_cast<uint64_t>(power >> 64);
    auto lower = static_cast<Wide>(leading) * high + static_cast<uint64_t>(static_cast<Wide>(leading) * static_cast<uint64_t>(power) >> 64);
    auto error = Wide{kPowerErrorLimit + 2};
    if (used < count) error += (static_cast<Wide>(high) + 1) << shift;
    auto upper = lower + error;
    int position = floorLog2PowerOfTen(scale) - 63 - shift;
    auto below = round(lower, position);
    auto above = upper < lower ? infinity : round(upper, position);
    if (below == above) return below;
    return below + isAboveMidpoint(below, digits, count, exponent);
}

}

}

extern "C" {

double Kotlin_native_FloatingPointParser_parseDoubleImpl(sora::String* digits, int32_t exponent) {
    return __builtin_bit_cast(double, sora::kDouble.parse(digits->narrow(), digits->length(), exponent));
}

float Kotlin_native_FloatingPointParser_parseFloatImpl(sora::String* digits, int32_t exponent) {
    return __builtin_bit_cast(float, static_cast<uint32_t>(sora::kFloat.parse(digits->narrow(), digits->length(), exponent)));
}

}
