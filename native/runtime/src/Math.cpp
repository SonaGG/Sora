#ifdef _WIN32
#define SORA_MATH_IMPORT __declspec(dllimport)
#define hypot _hypot
#define hypotf _hypotf
__asm__(".section .drectve,\"yni\"\n.ascii \" -defaultlib:ucrtbase\"\n.text\n");
#else
#define SORA_MATH_IMPORT
#endif

extern "C" {

SORA_MATH_IMPORT double acos(double);
SORA_MATH_IMPORT float acosf(float);
SORA_MATH_IMPORT double acosh(double);
SORA_MATH_IMPORT float acoshf(float);
SORA_MATH_IMPORT double asin(double);
SORA_MATH_IMPORT float asinf(float);
SORA_MATH_IMPORT double asinh(double);
SORA_MATH_IMPORT float asinhf(float);
SORA_MATH_IMPORT double atan(double);
SORA_MATH_IMPORT float atanf(float);
SORA_MATH_IMPORT double atanh(double);
SORA_MATH_IMPORT float atanhf(float);
SORA_MATH_IMPORT double cbrt(double);
SORA_MATH_IMPORT float cbrtf(float);
SORA_MATH_IMPORT double cos(double);
SORA_MATH_IMPORT float cosf(float);
SORA_MATH_IMPORT double cosh(double);
SORA_MATH_IMPORT float coshf(float);
SORA_MATH_IMPORT double exp(double);
SORA_MATH_IMPORT float expf(float);
SORA_MATH_IMPORT double expm1(double);
SORA_MATH_IMPORT float expm1f(float);
SORA_MATH_IMPORT double log(double);
SORA_MATH_IMPORT float logf(float);
SORA_MATH_IMPORT double log1p(double);
SORA_MATH_IMPORT float log1pf(float);
SORA_MATH_IMPORT double log10(double);
SORA_MATH_IMPORT float log10f(float);
SORA_MATH_IMPORT double log2(double);
SORA_MATH_IMPORT float log2f(float);
SORA_MATH_IMPORT double sin(double);
SORA_MATH_IMPORT float sinf(float);
SORA_MATH_IMPORT double sinh(double);
SORA_MATH_IMPORT float sinhf(float);
SORA_MATH_IMPORT double tan(double);
SORA_MATH_IMPORT float tanf(float);
SORA_MATH_IMPORT double tanh(double);
SORA_MATH_IMPORT float tanhf(float);
SORA_MATH_IMPORT double atan2(double, double);
SORA_MATH_IMPORT float atan2f(float, float);
SORA_MATH_IMPORT double hypot(double, double);
SORA_MATH_IMPORT float hypotf(float, float);
SORA_MATH_IMPORT double pow(double, double);
SORA_MATH_IMPORT float powf(float, float);
SORA_MATH_IMPORT double remainder(double, double);
SORA_MATH_IMPORT float remainderf(float, float);

}

#ifdef _WIN32
extern "C" {

extern double (*__imp_fmod)(double, double);
extern float (*__imp_fmodf)(float, float);

double fmod(double value, double divisor) { return __imp_fmod(value, divisor); }

float fmodf(float value, float divisor) { return __imp_fmodf(value, divisor); }

}
#endif

namespace {

template <typename F>
bool hasUndefinedPower(F base, F exponent) {
    return exponent != exponent || (__builtin_isinf(exponent) && __builtin_elementwise_abs(base) == 1);
}

}

extern "C" {

double Kotlin_math_acos(double x) { return acos(x); }

float Kotlin_math_acosf(float x) { return acosf(x); }

double Kotlin_math_acosh(double x) { return acosh(x); }

float Kotlin_math_acoshf(float x) { return acoshf(x); }

double Kotlin_math_asin(double x) { return asin(x); }

float Kotlin_math_asinf(float x) { return asinf(x); }

double Kotlin_math_asinh(double x) { return asinh(x); }

float Kotlin_math_asinhf(float x) { return asinhf(x); }

double Kotlin_math_atan(double x) { return atan(x); }

float Kotlin_math_atanf(float x) { return atanf(x); }

double Kotlin_math_atanh(double x) { return atanh(x); }

float Kotlin_math_atanhf(float x) { return atanhf(x); }

double Kotlin_math_cbrt(double x) { return cbrt(x); }

float Kotlin_math_cbrtf(float x) { return cbrtf(x); }

double Kotlin_math_cos(double x) { return cos(x); }

float Kotlin_math_cosf(float x) { return cosf(x); }

double Kotlin_math_cosh(double x) { return cosh(x); }

float Kotlin_math_coshf(float x) { return coshf(x); }

double Kotlin_math_exp(double x) { return exp(x); }

float Kotlin_math_expf(float x) { return expf(x); }

double Kotlin_math_expm1(double x) { return expm1(x); }

float Kotlin_math_expm1f(float x) { return expm1f(x); }

double Kotlin_math_ln(double x) { return log(x); }

float Kotlin_math_lnf(float x) { return logf(x); }

double Kotlin_math_ln1p(double x) { return log1p(x); }

float Kotlin_math_ln1pf(float x) { return log1pf(x); }

double Kotlin_math_log10(double x) { return log10(x); }

float Kotlin_math_log10f(float x) { return log10f(x); }

double Kotlin_math_log2(double x) { return log2(x); }

float Kotlin_math_log2f(float x) { return log2f(x); }

double Kotlin_math_sin(double x) { return sin(x); }

float Kotlin_math_sinf(float x) { return sinf(x); }

double Kotlin_math_sinh(double x) { return sinh(x); }

float Kotlin_math_sinhf(float x) { return sinhf(x); }

double Kotlin_math_tan(double x) { return tan(x); }

float Kotlin_math_tanf(float x) { return tanf(x); }

double Kotlin_math_tanh(double x) { return tanh(x); }

float Kotlin_math_tanhf(float x) { return tanhf(x); }

double Kotlin_math_atan2(double y, double x) { return atan2(y, x); }

float Kotlin_math_atan2f(float y, float x) { return atan2f(y, x); }

double Kotlin_math_hypot(double x, double y) { return hypot(x, y); }

float Kotlin_math_hypotf(float x, float y) { return hypotf(x, y); }

double Kotlin_math_Double_pow(double base, double exponent) {
    return hasUndefinedPower(base, exponent) ? __builtin_nan("") : pow(base, exponent);
}

float Kotlin_math_Float_pow(float base, float exponent) {
    if (exponent == 0) return 1;
    return hasUndefinedPower(base, exponent) ? __builtin_nanf("") : powf(base, exponent);
}

double Kotlin_math_Double_IEEErem(double value, double divisor) { return remainder(value, divisor); }

float Kotlin_math_Float_IEEErem(float value, float divisor) { return remainderf(value, divisor); }

}
