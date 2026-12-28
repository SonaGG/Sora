#include "Array.h"
#include "Decimal.h"
#include "FloatingDecimal.h"
#include "String.h"

namespace sora {

namespace {

constexpr int kFirstScientificExponent = 7;
constexpr int kLastSmallScientificExponent = -4;
constexpr size_t kMaximumFloatingLength = 32;

String* literal(const char* text, bool isNegative) {
    uint8_t buffer[kMaximumFloatingLength];
    size_t length = 0;
    if (isNegative) buffer[length++] = '-';
    while (*text) buffer[length++] = static_cast<uint8_t>(*text++);
    return String::fromBytes(buffer, length);
}

String* format(FloatingDecimal decimal, bool isNegative) {
    uint8_t digits[kMaximumDecimalLength];
    auto* cursor = writeDigits(decimal.digits, digits + sizeof(digits));
    auto* digitsEnd = digits + sizeof(digits);
    int exponent = decimal.exponent + static_cast<int>(digitsEnd - cursor) - 1;
    bool isScientific = exponent >= kFirstScientificExponent || exponent <= kLastSmallScientificExponent;
    uint8_t text[kMaximumFloatingLength];
    auto* target = text;
    if (isNegative) *target++ = '-';
    int position = isScientific ? 0 : exponent;
    if (position < 0) {
        *target++ = '0';
        *target++ = '.';
        while (++position < 0) *target++ = '0';
        while (cursor < digitsEnd) *target++ = *cursor++;
    } else {
        for (; position >= 0; --position) *target++ = cursor < digitsEnd ? *cursor++ : '0';
        *target++ = '.';
        do *target++ = cursor < digitsEnd ? *cursor++ : '0';
        while (cursor < digitsEnd);
    }
    if (isScientific) {
        *target++ = 'E';
        uint8_t buffer[kMaximumDecimalLength];
        auto* bufferEnd = buffer + sizeof(buffer);
        for (auto* source = writeDecimal(exponent, bufferEnd); source < bufferEnd;) *target++ = *source++;
    }
    return String::fromBytes(text, static_cast<size_t>(target - text));
}

String* floatingToString(uint64_t bits, int mantissaBits, int exponentBits) {
    bool isNegative = bits >> (mantissaBits + exponentBits);
    auto mantissa = bits & ((uint64_t{1} << mantissaBits) - 1);
    int maximum = (1 << exponentBits) - 1;
    int biased = static_cast<int>(bits >> mantissaBits) & maximum;
    if (biased == maximum) return mantissa ? literal("NaN", false) : literal("Infinity", isNegative);
    int exponent = 1 - (maximum >> 1) - mantissaBits;
    bool isPowerOfTwo = biased && !mantissa;
    if (biased) {
        mantissa |= uint64_t{1} << mantissaBits;
        exponent += biased - 1;
    } else if (!mantissa) {
        return literal("0.0", isNegative);
    } else if (mantissaBits == 52) {
        if (mantissa == 1) return format({49, -325}, isNegative);
    } else if (mantissa < 8) {
        mantissa *= 4;
        exponent -= 2;
    }
    return format(FloatingDecimal::shortest(mantissa, exponent, isPowerOfTwo, mantissaBits == 52), isNegative);
}

}

}

extern "C" {

sora::String* sora_double_to_string(double value) { return sora::floatingToString(__builtin_bit_cast(uint64_t, value), 52, 11); }

sora::String* sora_float_to_string(float value) { return sora::floatingToString(__builtin_bit_cast(uint32_t, value), 23, 8); }

void Kotlin_native_NumberConverter_bigIntDigitGeneratorInstImpl(sora::Array* results, sora::Array* digits, int64_t mantissa,
                                                                int32_t exponent, bool isDenormalized, bool mantissaIsZero, int32_t precision) {
    auto decimal = sora::FloatingDecimal::shortest(static_cast<uint64_t>(mantissa), exponent, mantissaIsZero && !isDenormalized,
                                                 precision == 52);
    uint8_t buffer[sora::kMaximumDecimalLength];
    auto* end = buffer + sizeof(buffer);
    auto* cursor = sora::writeDigits(decimal.digits, end);
    auto count = static_cast<int32_t>(end - cursor);
    for (int32_t index = 0; index < count; ++index) digits->elements<int32_t>()[index] = cursor[index] - '0';
    results->elements<int32_t>()[0] = count;
    results->elements<int32_t>()[1] = 0;
    results->elements<int32_t>()[2] = decimal.exponent + count - 1;
}

}
