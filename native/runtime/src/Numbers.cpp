#include "Decimal.h"
#include "String.h"

namespace sora {

namespace {

template <typename I, typename F>
I saturate(F value) {
    constexpr I maximum = static_cast<I>(~(uint64_t{1} << (sizeof(I) * 8 - 1)));
    constexpr I minimum = -maximum - 1;
    if (value >= -static_cast<F>(minimum)) return maximum;
    if (value >= static_cast<F>(minimum)) return static_cast<I>(value);
    return value != value ? 0 : minimum;
}

String* toRadix(uint64_t magnitude, uint32_t radix, bool isNegative) {
    uint8_t digits[65];
    auto* cursor = digits + sizeof(digits);
    do {
        uint32_t digit;
        if (magnitude > UINT32_MAX) {
            digit = static_cast<uint32_t>(magnitude % radix);
            magnitude /= radix;
        } else {
            digit = static_cast<uint32_t>(magnitude) % radix;
            magnitude = static_cast<uint32_t>(magnitude) / radix;
        }
        *--cursor = static_cast<uint8_t>(digit + (digit < 10 ? '0' : 'a' - 10));
    } while (magnitude);
    if (isNegative) *--cursor = '-';
    return String::fromBytes(cursor, static_cast<size_t>(digits + sizeof(digits) - cursor));
}

}

}

extern "C" {

int32_t Kotlin_Int_countOneBits(int32_t value) { return __builtin_popcount(static_cast<uint32_t>(value)); }

int32_t Kotlin_Long_countOneBits(int64_t value) { return __builtin_popcountll(static_cast<uint64_t>(value)); }

int32_t Kotlin_Int_countTrailingZeroBits(int32_t value) { return __builtin_ctz(static_cast<uint32_t>(value)); }

int32_t Kotlin_Long_countTrailingZeroBits(int64_t value) { return __builtin_ctzll(static_cast<uint64_t>(value)); }

int32_t Kotlin_Int_countLeadingZeroBits(int32_t value) { return __builtin_clz(static_cast<uint32_t>(value)); }

int32_t Kotlin_Long_countLeadingZeroBits(int64_t value) { return __builtin_clzll(static_cast<uint64_t>(value)); }

int32_t Kotlin_Float_toInt(float value) { return sora::saturate<int32_t>(value); }

int64_t Kotlin_Float_toLong(float value) { return sora::saturate<int64_t>(value); }

int32_t Kotlin_Double_toInt(double value) { return sora::saturate<int32_t>(value); }

int64_t Kotlin_Double_toLong(double value) { return sora::saturate<int64_t>(value); }

bool Kotlin_Float_isNaN(float value) { return value != value; }

bool Kotlin_Double_isNaN(double value) { return value != value; }

bool Kotlin_Float_isInfinite(float value) { return __builtin_isinf(value); }

bool Kotlin_Double_isInfinite(double value) { return __builtin_isinf(value); }

float Kotlin_native_int_bits_to_float(int32_t bits) { return __builtin_bit_cast(float, bits); }

double Kotlin_native_long_bits_to_double(int64_t bits) { return __builtin_bit_cast(double, bits); }

sora::String* Kotlin_Int_toStringRadix(int32_t value, int32_t radix) {
    auto magnitude = value < 0 ? 0 - static_cast<uint32_t>(value) : static_cast<uint32_t>(value);
    return sora::toRadix(magnitude, static_cast<uint32_t>(radix), value < 0);
}

sora::String* Kotlin_Long_toStringRadix(int64_t value, int32_t radix) {
    auto magnitude = value < 0 ? 0 - static_cast<uint64_t>(value) : static_cast<uint64_t>(value);
    return sora::toRadix(magnitude, static_cast<uint32_t>(radix), value < 0);
}

}
