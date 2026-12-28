#include "Decimal.h"
#include "PowersOfTen.h"
#include "String.h"

namespace sora {

namespace {

constexpr int kMantissaBits = 52;
constexpr int kExponentBias = 1075;
constexpr uint64_t kGroup = 1000000000;
constexpr int kGroupDigits = 9;

uint64_t takeGroup(Wide& value) {
    uint64_t remainder = 0;
    Wide quotient = 0;
    for (int shift = 96; shift >= 0; shift -= 32) {
        auto part = remainder << 32 | static_cast<uint32_t>(value >> shift);
        quotient |= static_cast<Wide>(part / kGroup) << shift;
        remainder = part % kGroup;
    }
    value = quotient;
    return remainder;
}

uint8_t* writeWide(Wide value, uint8_t* end) {
    while (value >> 64) {
        auto group = takeGroup(value);
        for (int index = 0; index < kGroupDigits; ++index, group /= 10) *--end = static_cast<uint8_t>('0' + group % 10);
    }
    return writeDigits(static_cast<uint64_t>(value), end);
}

Wide roundedShift(Wide value, int shift) {
    if (shift > 127) return 0;
    auto half = Wide{1} << (shift - 1);
    auto rest = value & (half - 1 + half);
    auto quotient = value >> shift;
    return quotient + (rest > half || (rest == half && (quotient & 1)));
}

}

}

extern "C" sora::String* Kotlin_DurationValue_formatToExactDecimals(double value, int32_t decimals) {
    auto bits = __builtin_bit_cast(uint64_t, value);
    auto mantissa = bits & ((uint64_t{1} << sora::kMantissaBits) - 1);
    auto exponent = static_cast<int>(bits >> sora::kMantissaBits & 0x7FF);
    if (exponent) mantissa |= uint64_t{1} << sora::kMantissaBits;
    else exponent = 1;
    exponent -= sora::kExponentBias;
    auto scaled = static_cast<sora::Wide>(mantissa) * (sora::kPowersOfFive[decimals] << decimals);
    scaled = exponent >= 0 ? scaled << exponent : sora::roundedShift(scaled, -exponent);
    uint8_t text[48];
    auto* end = text + sizeof(text);
    auto* cursor = sora::writeWide(scaled, end);
    while (end - cursor <= decimals) *--cursor = '0';
    if (decimals) {
        auto wholeDigits = end - cursor - decimals;
        --cursor;
        for (ptrdiff_t index = 0; index < wholeDigits; ++index) cursor[index] = cursor[index + 1];
        cursor[wholeDigits] = '.';
    }
    if (bits >> 63) *--cursor = '-';
    return sora::String::fromBytes(cursor, static_cast<size_t>(end - cursor));
}
