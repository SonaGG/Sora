#include "TestSupport.h"

extern "C" {

int32_t Kotlin_Double_toInt(double value);
int64_t Kotlin_Double_toLong(double value);
int32_t Kotlin_Float_toInt(float value);
int64_t Kotlin_Float_toLong(float value);
bool Kotlin_Double_isNaN(double value);
bool Kotlin_Double_isInfinite(double value);
bool Kotlin_Float_isInfinite(float value);
int32_t Kotlin_Int_countLeadingZeroBits(int32_t value);
int32_t Kotlin_Long_countTrailingZeroBits(int64_t value);
int32_t Kotlin_Long_countOneBits(int64_t value);
sora::String* Kotlin_Int_toStringRadix(int32_t value, int32_t radix);
sora::String* Kotlin_Long_toStringRadix(int64_t value, int32_t radix);
sora::String* Kotlin_Long_toString(int64_t value);
sora::String* Kotlin_DurationValue_formatToExactDecimals(double value, int32_t decimals);
sora::String* sora_double_to_string(double value);
sora::String* sora_float_to_string(float value);
double Kotlin_native_FloatingPointParser_parseDoubleImpl(sora::String* digits, int32_t exponent);
float Kotlin_native_FloatingPointParser_parseFloatImpl(sora::String* digits, int32_t exponent);

}

namespace sora::test {

namespace {

constexpr double kInfinity = __builtin_inf();

void testConversions() {
    EXPECT(Kotlin_Double_toInt(__builtin_nan("")) == 0 && Kotlin_Double_toLong(__builtin_nan("")) == 0);
    EXPECT(Kotlin_Double_toInt(2147483646.9) == 2147483646 && Kotlin_Double_toInt(2147483648.0) == INT32_MAX);
    EXPECT(Kotlin_Double_toInt(-2147483648.9) == INT32_MIN && Kotlin_Double_toInt(-kInfinity) == INT32_MIN);
    EXPECT(Kotlin_Double_toInt(-1.9) == -1 && Kotlin_Double_toInt(kInfinity) == INT32_MAX);
    EXPECT(Kotlin_Double_toLong(9.3e18) == INT64_MAX && Kotlin_Double_toLong(-9.3e18) == INT64_MIN);
    EXPECT(Kotlin_Double_toLong(9223372036854774784.0) == 9223372036854774784);
    EXPECT(Kotlin_Float_toInt(2147483520.0f) == 2147483520 && Kotlin_Float_toInt(2147483648.0f) == INT32_MAX);
    EXPECT(Kotlin_Float_toLong(-1e30f) == INT64_MIN && Kotlin_Float_toLong(__builtin_nanf("")) == 0);
    EXPECT(Kotlin_Double_isNaN(__builtin_nan("")) && !Kotlin_Double_isNaN(kInfinity));
    EXPECT(Kotlin_Double_isInfinite(-kInfinity) && !Kotlin_Double_isInfinite(__builtin_nan("")) && !Kotlin_Double_isInfinite(1e308));
    EXPECT(Kotlin_Float_isInfinite(__builtin_inff()) && !Kotlin_Float_isInfinite(3e38f));
    EXPECT(Kotlin_Int_countLeadingZeroBits(1) == 31 && Kotlin_Int_countLeadingZeroBits(-1) == 0);
    EXPECT(Kotlin_Long_countTrailingZeroBits(INT64_MIN) == 63 && Kotlin_Long_countOneBits(-2) == 63);
}

void testIntegers() {
    EXPECT(matches(Kotlin_Int_toStringRadix(0, 2), u"0"));
    EXPECT(matches(Kotlin_Int_toStringRadix(INT32_MIN, 2), u"-10000000000000000000000000000000"));
    EXPECT(matches(Kotlin_Int_toStringRadix(255, 16), u"ff"));
    EXPECT(matches(Kotlin_Long_toStringRadix(INT64_MIN, 36), u"-1y2p0ij32e8e8"));
    EXPECT(matches(Kotlin_Long_toStringRadix(INT64_MIN, 2), u"-1000000000000000000000000000000000000000000000000000000000000000"));
    EXPECT(matches(Kotlin_Long_toStringRadix(INT64_MAX, 7), u"22341010611245052052300"));
    EXPECT(matches(Kotlin_Long_toString(INT64_MIN), u"-9223372036854775808"));
}

void testText() {
    EXPECT(matches(sora_double_to_string(0.0), u"0.0") && matches(sora_double_to_string(-0.0), u"-0.0"));
    EXPECT(matches(sora_double_to_string(__builtin_nan("")), u"NaN") && matches(sora_double_to_string(-kInfinity), u"-Infinity"));
    EXPECT(matches(sora_double_to_string(1.0), u"1.0") && matches(sora_double_to_string(-120.5), u"-120.5"));
    EXPECT(matches(sora_double_to_string(0.1 + 0.2), u"0.30000000000000004") && matches(sora_double_to_string(0.001), u"0.001"));
    EXPECT(matches(sora_double_to_string(9999999.0), u"9999999.0") && matches(sora_double_to_string(1e7), u"1.0E7"));
    EXPECT(matches(sora_double_to_string(0.00012), u"1.2E-4") && matches(sora_double_to_string(5e-324), u"4.9E-324"));
    EXPECT(matches(sora_double_to_string(1.7976931348623157e308), u"1.7976931348623157E308"));
    EXPECT(matches(sora_double_to_string(1e23), u"1.0E23"));
    EXPECT(matches(sora_double_to_string(0x1p-1019), u"1.780059086805761E-307") && matches(sora_double_to_string(0x1p1000), u"1.0715086071862673E301"));
    EXPECT(matches(sora_float_to_string(0x1p-119f), u"1.5046328E-36") && matches(sora_float_to_string(0x1p67f), u"1.4757395E20"));
    EXPECT(matches(sora_float_to_string(0.1f), u"0.1") && matches(sora_float_to_string(1.4e-45f), u"1.4E-45"));
    EXPECT(matches(sora_float_to_string(3.4028235e38f), u"3.4028235E38") && matches(sora_float_to_string(-16777216.0f), u"-1.6777216E7"));
}

void testParsing() {
    EXPECT(Kotlin_native_FloatingPointParser_parseDoubleImpl(text(u"15"), -1) == 1.5);
    EXPECT(Kotlin_native_FloatingPointParser_parseDoubleImpl(text(u"9007199254740993"), 0) == 9007199254740992.0);
    EXPECT(Kotlin_native_FloatingPointParser_parseDoubleImpl(text(u"9007199254740995"), 0) == 9007199254740996.0);
    EXPECT(Kotlin_native_FloatingPointParser_parseDoubleImpl(text(u"900719925474099300000000000000000000000001"), -26) == 9007199254740994.0);
    EXPECT(Kotlin_native_FloatingPointParser_parseDoubleImpl(text(u"17976931348623157"), 292) == 1.7976931348623157e308);
    EXPECT(Kotlin_native_FloatingPointParser_parseDoubleImpl(text(u"17976931348623159"), 292) == kInfinity);
    EXPECT(Kotlin_native_FloatingPointParser_parseDoubleImpl(text(u"3"), -324) == 5e-324);
    EXPECT(Kotlin_native_FloatingPointParser_parseDoubleImpl(text(u"2"), -324) == 0);
    EXPECT(Kotlin_native_FloatingPointParser_parseFloatImpl(text(u"16777217"), 0) == 16777216.0f);
    EXPECT(Kotlin_native_FloatingPointParser_parseFloatImpl(text(u"34028235"), 31) == 3.4028235e38f);
    EXPECT(Kotlin_native_FloatingPointParser_parseFloatImpl(text(u"34028236"), 31) == __builtin_inff());
}

void testFixedDecimals() {
    EXPECT(matches(Kotlin_DurationValue_formatToExactDecimals(1.5, 0), u"2") && matches(Kotlin_DurationValue_formatToExactDecimals(2.5, 0), u"2"));
    EXPECT(matches(Kotlin_DurationValue_formatToExactDecimals(-0.25, 1), u"-0.2") && matches(Kotlin_DurationValue_formatToExactDecimals(0.1, 3), u"0.100"));
    EXPECT(matches(Kotlin_DurationValue_formatToExactDecimals(999.9999, 2), u"1000.00") && matches(Kotlin_DurationValue_formatToExactDecimals(0, 2), u"0.00"));
    EXPECT(matches(Kotlin_DurationValue_formatToExactDecimals(4611686018427387904.0 * 1000000, 12), u"4611686018427387904000000.000000000000"));
    EXPECT(matches(Kotlin_DurationValue_formatToExactDecimals(1e-300, 12), u"0.000000000000"));
}

}

void testNumbers() {
    testConversions();
    testIntegers();
    testText();
    testParsing();
    testFixedDecimals();
}

}
