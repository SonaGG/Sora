#include "TestSupport.h"

extern "C" {

double Kotlin_math_floor(double x);
double Kotlin_math_ceil(double x);
double Kotlin_math_round(double x);
float Kotlin_math_roundf(float x);
double Kotlin_math_sqrt(double x);
double Kotlin_math_sin(double x);
double Kotlin_math_hypot(double x, double y);
float Kotlin_math_atan2f(float y, float x);
double Kotlin_math_asinh(double x);
double Kotlin_math_Double_pow(double base, double exponent);
double Kotlin_math_Double_IEEErem(double value, double divisor);
double Kotlin_math_Double_nextUp(double value);
double Kotlin_math_Double_nextDown(double value);
double Kotlin_math_Double_nextTowards(double value, double target);
float Kotlin_math_Float_nextUp(float value);
double Kotlin_math_Double_withSign(double value, double sign);
bool Kotlin_math_Double_signBit(double value);
int32_t Kotlin_math_absi(int32_t x);

}

namespace sora::test {

namespace {

constexpr double kInfinity = __builtin_inf();

bool isSame(double left, double right) { return __builtin_bit_cast(uint64_t, left) == __builtin_bit_cast(uint64_t, right); }

}

void testMath() {
    EXPECT(Kotlin_math_floor(2.7) == 2 && Kotlin_math_floor(-2.1) == -3 && isSame(Kotlin_math_floor(-0.0), -0.0));
    EXPECT(isSame(Kotlin_math_floor(0.3), 0.0) && Kotlin_math_floor(-0.3) == -1 && Kotlin_math_floor(-kInfinity) == -kInfinity);
    EXPECT(Kotlin_math_ceil(2.1) == 3 && isSame(Kotlin_math_ceil(-0.3), -0.0) && Kotlin_math_ceil(4503599627370497.0) == 4503599627370497.0);
    EXPECT(Kotlin_math_round(2.5) == 2 && Kotlin_math_round(3.5) == 4 && isSame(Kotlin_math_round(-0.5), -0.0));
    EXPECT(Kotlin_math_round(0.49999999999999994) == 0 && Kotlin_math_round(4503599627370495.5) == 4503599627370496.0);
    EXPECT(Kotlin_math_roundf(-1.5f) == -2 && Kotlin_math_floor(__builtin_nan("")) != Kotlin_math_floor(__builtin_nan("")));
    EXPECT(Kotlin_math_sqrt(2.25) == 1.5 && Kotlin_math_sin(0) == 0 && Kotlin_math_hypot(3, 4) == 5);
    EXPECT(Kotlin_math_hypot(kInfinity, __builtin_nan("")) == kInfinity && Kotlin_math_atan2f(0, 1) == 0);
    EXPECT(Kotlin_math_asinh(1e300) > 691 && Kotlin_math_asinh(1e300) < 692);
    EXPECT(Kotlin_math_Double_pow(2, 10) == 1024 && Kotlin_math_Double_pow(__builtin_nan(""), 0) == 1);
    EXPECT(!(Kotlin_math_Double_pow(1, __builtin_nan("")) == 1) && !(Kotlin_math_Double_pow(-1, kInfinity) == 1));
    EXPECT(Kotlin_math_Double_IEEErem(5, 3) == -1);
    EXPECT(Kotlin_math_Double_nextUp(0) == 5e-324 && Kotlin_math_Double_nextUp(-0.0) == 5e-324 && Kotlin_math_Double_nextDown(0) == -5e-324);
    EXPECT(isSame(Kotlin_math_Double_nextUp(-5e-324), -0.0) && Kotlin_math_Double_nextUp(kInfinity) == kInfinity);
    EXPECT(Kotlin_math_Double_nextUp(-kInfinity) == -1.7976931348623157e308 && Kotlin_math_Double_nextUp(1.7976931348623157e308) == kInfinity);
    EXPECT(isSame(Kotlin_math_Double_nextTowards(0.0, -0.0), -0.0) && Kotlin_math_Double_nextTowards(1, 0) == 0.99999999999999989);
    EXPECT(Kotlin_math_Double_nextTowards(1, __builtin_nan("")) != 1 && Kotlin_math_Float_nextUp(1) == 1.00000012f);
    EXPECT(isSame(Kotlin_math_Double_withSign(3, -0.0), -3) && Kotlin_math_Double_signBit(-0.0) && !Kotlin_math_Double_signBit(1));
    EXPECT(Kotlin_math_absi(INT32_MIN) == INT32_MIN && Kotlin_math_absi(-7) == 7);
}

}
