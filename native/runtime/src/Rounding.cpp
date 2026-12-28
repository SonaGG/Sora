#include <cstdint>

namespace sora {

namespace {

template <typename F>
struct FloatingBits;

template <>
struct FloatingBits<double> {
    using Integer = int64_t;
    static constexpr double kFirstWhole = 0x1p52;
};

template <>
struct FloatingBits<float> {
    using Integer = int32_t;
    static constexpr float kFirstWhole = 0x1p23f;
};

template <typename F>
F withSign(F magnitude, F sign) {
    return __builtin_elementwise_copysign(magnitude, sign);
}

template <typename F>
F floor(F value) {
    if (!(__builtin_elementwise_abs(value) < FloatingBits<F>::kFirstWhole)) return value;
    auto whole = static_cast<F>(static_cast<typename FloatingBits<F>::Integer>(value));
    return withSign(whole - static_cast<F>(whole > value), value);
}

template <typename F>
F ceil(F value) {
    return -floor(-value);
}

template <typename F>
F roundToEven(F value) {
    if (!(__builtin_elementwise_abs(value) < FloatingBits<F>::kFirstWhole)) return value;
    auto bias = withSign(FloatingBits<F>::kFirstWhole, value);
    return withSign(value + bias - bias, value);
}

template <typename F>
F nextUp(F value) {
    using Integer = typename FloatingBits<F>::Integer;
    if (!(value < static_cast<F>(__builtin_inf()))) return value;
    auto bits = __builtin_bit_cast(Integer, value + 0);
    return __builtin_bit_cast(F, bits + (bits < 0 ? -1 : 1));
}

template <typename F>
F nextTowards(F value, F target) {
    if (value < target) return nextUp(value);
    if (value > target) return -nextUp(-value);
    return value == target ? target : value + target;
}

}

}

extern "C" {

double Kotlin_math_sqrt(double x) { return __builtin_elementwise_sqrt(x); }

float Kotlin_math_sqrtf(float x) { return __builtin_elementwise_sqrt(x); }

double Kotlin_math_ceil(double x) { return sora::ceil(x); }

float Kotlin_math_ceilf(float x) { return sora::ceil(x); }

double Kotlin_math_floor(double x) { return sora::floor(x); }

float Kotlin_math_floorf(float x) { return sora::floor(x); }

double Kotlin_math_round(double x) { return sora::roundToEven(x); }

float Kotlin_math_roundf(float x) { return sora::roundToEven(x); }

double Kotlin_math_abs(double x) { return __builtin_elementwise_abs(x); }

float Kotlin_math_absf(float x) { return __builtin_elementwise_abs(x); }

double Kotlin_native_NumberConverter_ceil(double x) { return sora::ceil(x); }

int32_t Kotlin_math_absi(int32_t x) { return static_cast<int32_t>(x < 0 ? 0 - static_cast<uint32_t>(x) : static_cast<uint32_t>(x)); }

int64_t Kotlin_math_absl(int64_t x) { return static_cast<int64_t>(x < 0 ? 0 - static_cast<uint64_t>(x) : static_cast<uint64_t>(x)); }

double Kotlin_math_Double_withSign(double value, double sign) { return sora::withSign(value, sign); }

bool Kotlin_math_Double_signBit(double value) { return __builtin_bit_cast(int64_t, value) < 0; }

double Kotlin_math_Double_nextUp(double value) { return sora::nextUp(value); }

double Kotlin_math_Double_nextDown(double value) { return -sora::nextUp(-value); }

double Kotlin_math_Double_nextTowards(double value, double target) { return sora::nextTowards(value, target); }

float Kotlin_math_Float_withSign(float value, float sign) { return sora::withSign(value, sign); }

bool Kotlin_math_Float_signBit(float value) { return __builtin_bit_cast(int32_t, value) < 0; }

float Kotlin_math_Float_nextUp(float value) { return sora::nextUp(value); }

float Kotlin_math_Float_nextDown(float value) { return -sora::nextUp(-value); }

float Kotlin_math_Float_nextTowards(float value, float target) { return sora::nextTowards(value, target); }

}
