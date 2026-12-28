#include "TestSupport.h"

extern "C" {

sora::String* Kotlin_String_subSequence(sora::String* string, int32_t start, int32_t end);
sora::String* Kotlin_String_unsafeStringFromCharArray(sora::Array* array, int32_t start, int32_t size);
sora::Array* Kotlin_String_toCharArray(sora::String* string, sora::Array* target, int32_t offset, int32_t start, int32_t size);
int32_t Kotlin_StringBuilder_insertString(sora::Array* target, int32_t offset, sora::String* string, int32_t start, int32_t size);
int32_t Kotlin_StringBuilder_insertInt(sora::Array* target, int32_t offset, int32_t value);
sora::String* Kotlin_String_replace(sora::String* string, char16_t before, char16_t after);
int32_t Kotlin_String_indexOfChar(sora::String* string, char16_t unit, int32_t from);
int32_t Kotlin_String_lastIndexOfChar(sora::String* string, char16_t unit, int32_t from);
int32_t Kotlin_String_indexOfString(sora::String* string, sora::String* pattern, int32_t from);
bool Kotlin_String_unsafeRangeEquals(sora::String* string, int32_t offset, sora::String* other, int32_t otherOffset, int32_t length);
int32_t Kotlin_String_hashCode(sora::String* string);
int32_t Kotlin_String_compareTo(sora::String* left, sora::String* right);
bool Kotlin_String_equals(sora::String* string, sora::Object* other);
sora::String* Kotlin_String_plusImpl(sora::String* left, sora::String* right);
bool Kotlin_Char_isISOControl(char16_t unit);
bool Kotlin_Char_isHighSurrogate(char16_t unit);
bool Kotlin_Char_isLowSurrogate(char16_t unit);

}

namespace sora::test {

namespace {

constexpr size_t kLength = 70;

void testSlices() {
    Handle<String> wide(text(u"caf\u00E9 \u4F60\u597D \U0001F600!"));
    EXPECT(matches(Kotlin_String_subSequence(wide, 0, 5), u"caf\u00E9 "));
    EXPECT(matches(Kotlin_String_subSequence(wide, 4, 7), u" \u4F60\u597D"));
    EXPECT(matches(Kotlin_String_subSequence(wide, 10, 11), u"!"));
    EXPECT(matches(Kotlin_String_subSequence(wide, 9, 11), u"\xDE00!"));
    EXPECT(matches(Kotlin_String_subSequence(wide, 11, 11), u""));
    EXPECT(Kotlin_String_subSequence(wide, 0, 11) == wide.get());
    Handle<String> prefix(text(u"caf"));
    EXPECT(Kotlin_String_equals(Kotlin_String_subSequence(wide, 0, 3), prefix));
    EXPECT(catching([&] { Kotlin_String_subSequence(wide, -1, 2); }) == Thrown::kArrayIndexOutOfBounds);
    EXPECT(catching([&] { Kotlin_String_subSequence(wide, 0, 12); }) == Thrown::kArrayIndexOutOfBounds);
    EXPECT(catching([&] { Kotlin_String_subSequence(wide, 3, 2); }) == Thrown::kArrayIndexOutOfBounds);
    EXPECT(catching([&] { Kotlin_String_subSequence(wide, 0, -1); }) == Thrown::kArrayIndexOutOfBounds);
    Handle<Array> units(Array::create(sora_char_array_type, 12));
    EXPECT(Kotlin_String_toCharArray(wide, units, 1, 3, 4) == units.get());
    EXPECT(contains<char16_t>(units, {0, 0xE9, u' ', 0x4F60, 0x597D, 0, 0, 0, 0, 0, 0, 0}));
    EXPECT(matches(Kotlin_String_unsafeStringFromCharArray(units, 1, 2), u"\u00E9 "));
    EXPECT(matches(Kotlin_String_unsafeStringFromCharArray(units, 2, 2), u" \u4F60"));
    EXPECT(matches(Kotlin_String_unsafeStringFromCharArray(units, 12, 0), u""));
    Handle<String> digits(text(u"0123456789ab"));
    EXPECT(Kotlin_StringBuilder_insertString(units, 0, digits, 1, 10) == 10);
    EXPECT(matches(Kotlin_String_unsafeStringFromCharArray(units, 0, 10), u"123456789a"));
    EXPECT(Kotlin_StringBuilder_insertInt(units, 1, INT32_MIN) == 11);
    EXPECT(matches(Kotlin_String_unsafeStringFromCharArray(units, 0, 12), u"1-2147483648"));
    EXPECT(Kotlin_StringBuilder_insertInt(units, 0, 0) == 1);
}

void testReplace() {
    Handle<String> narrow(text(u"a-b-c-d-e-f-g-h-i-j-k-l-m"));
    EXPECT(matches(Kotlin_String_replace(narrow, '-', '+'), u"a+b+c+d+e+f+g+h+i+j+k+l+m"));
    EXPECT(matches(Kotlin_String_replace(narrow, '-', 0x2013), u"a\u2013b\u2013c\u2013d\u2013e\u2013f\u2013g\u2013h\u2013i\u2013j\u2013k\u2013l\u2013m"));
    EXPECT(Kotlin_String_replace(narrow, 0x4F60, 'x') == narrow.get());
    EXPECT(Kotlin_String_replace(narrow, 0x012D, 'x') == narrow.get());
    Handle<String> wide(text(u"\u2013one\u2013two\u2013three\u00FF"));
    EXPECT(matches(Kotlin_String_replace(wide, 0x2013, '-'), u"-one-two-three\u00FF"));
    EXPECT(matches(Kotlin_String_replace(wide, 'e', 0x2014), u"\u2013on\u2014\u2013two\u2013thr\u2014\u2014\u00FF"));
    EXPECT(matches(Kotlin_String_replace(text(u""), 'a', 'b'), u""));
}

void checkSearch(char16_t other, char16_t needle) {
    char16_t units[kLength];
    for (auto& unit : units) unit = other;
    for (size_t length = 0; length <= kLength; length += 1 + length / 5) {
        Handle<String> none(String::fromUnits(units, length));
        EXPECT(Kotlin_String_indexOfChar(none, needle, 0) == -1);
        EXPECT(Kotlin_String_lastIndexOfChar(none, needle, INT32_MAX) == -1);
        for (size_t index = 0; index < length; index += 1 + length / 20) {
            units[index] = needle;
            auto position = static_cast<int32_t>(index);
            Handle<String> string(String::fromUnits(units, length));
            EXPECT(Kotlin_String_indexOfChar(string, needle, INT32_MIN) == position);
            EXPECT(Kotlin_String_indexOfChar(string, needle, position) == position);
            EXPECT(Kotlin_String_indexOfChar(string, needle, position + 1) == -1);
            EXPECT(Kotlin_String_lastIndexOfChar(string, needle, INT32_MAX) == position);
            EXPECT(Kotlin_String_lastIndexOfChar(string, needle, position) == position);
            EXPECT(Kotlin_String_lastIndexOfChar(string, needle, position - 1) == -1);
            Handle<String> pattern(String::fromUnits(&needle, 1));
            EXPECT(Kotlin_String_indexOfString(string, pattern, 0) == position);
            EXPECT(Kotlin_String_indexOfString(string, pattern, position + 1) == -1);
            if (index + 3 <= length) {
                Handle<String> longer(String::fromUnits(units + index, 3));
                EXPECT(Kotlin_String_indexOfString(string, longer, 0) == position);
                EXPECT(Kotlin_String_indexOfString(string, longer, position) == position);
                EXPECT(Kotlin_String_unsafeRangeEquals(string, position, longer, 0, 3));
                EXPECT(!Kotlin_String_unsafeRangeEquals(string, position, longer, 1, 2));
            }
            units[index] = other;
        }
    }
}

void testSearch() {
    checkSearch('a', 'b');
    checkSearch(0xFF, 0);
    checkSearch('a', 0x4F60);
    checkSearch(0x4F60, 'a');
    checkSearch(0x4F60, 0x4F61);
    Handle<String> narrow(text(u"abcabcabd"));
    Handle<String> wide(text(u"\u4F60abcabcabd"));
    Handle<String> empty(text(u""));
    Handle<String> tail(text(u"abd"));
    Handle<String> foreign(text(u"\u0161bd"));
    EXPECT(Kotlin_String_indexOfString(narrow, tail, 0) == 6);
    EXPECT(Kotlin_String_indexOfString(wide, tail, 0) == 7);
    EXPECT(Kotlin_String_indexOfString(narrow, foreign, 0) == -1);
    EXPECT(Kotlin_String_indexOfString(narrow, empty, 4) == 4);
    EXPECT(Kotlin_String_indexOfString(narrow, empty, 99) == 9);
    EXPECT(Kotlin_String_indexOfString(empty, empty, -5) == 0);
    EXPECT(Kotlin_String_indexOfString(empty, narrow, 0) == -1);
    EXPECT(Kotlin_String_indexOfString(narrow, narrow, 0) == 0);
    EXPECT(Kotlin_String_indexOfString(narrow, narrow, 1) == -1);
    EXPECT(Kotlin_String_indexOfString(narrow, narrow, INT32_MAX) == -1);
    EXPECT(Kotlin_String_unsafeRangeEquals(narrow, 0, wide, 1, 9));
    EXPECT(!Kotlin_String_unsafeRangeEquals(narrow, 0, wide, 0, 9));
    EXPECT(Kotlin_String_unsafeRangeEquals(narrow, 9, wide, 10, 0));
}

void testBasics() {
    Handle<String> narrow(text(u"abcdefgh\u00FF"));
    Handle<String> wide(text(u"abcdefgh\u0100"));
    EXPECT(Kotlin_String_compareTo(narrow, wide) == -1);
    EXPECT(Kotlin_String_compareTo(wide, narrow) == 1);
    Handle<String> shorter(text(u"abc"));
    EXPECT(Kotlin_String_compareTo(shorter, narrow) == -1);
    EXPECT(Kotlin_String_compareTo(narrow, narrow) == 0);
    EXPECT(Kotlin_String_hashCode(text(u"")) == 0);
    EXPECT(Kotlin_String_hashCode(text(u"hello world")) == 1794106052);
    EXPECT(Kotlin_String_hashCode(text(u"\u4F60\u597D")) == 0x4F60 * 31 + 0x597D);
    EXPECT(matches(Kotlin_String_plusImpl(narrow, wide), u"abcdefgh\u00FFabcdefgh\u0100"));
    EXPECT(matches(Kotlin_String_plusImpl(wide, narrow), u"abcdefgh\u0100abcdefgh\u00FF"));
    int controls = 0;
    int high = 0;
    int low = 0;
    for (uint32_t unit = 0; unit < 0x10000; ++unit) {
        bool isControl = unit <= 0x1F || (unit >= 0x7F && unit <= 0x9F);
        controls += Kotlin_Char_isISOControl(static_cast<char16_t>(unit)) != isControl;
        high += Kotlin_Char_isHighSurrogate(static_cast<char16_t>(unit)) != (unit >= 0xD800 && unit <= 0xDBFF);
        low += Kotlin_Char_isLowSurrogate(static_cast<char16_t>(unit)) != (unit >= 0xDC00 && unit <= 0xDFFF);
    }
    EXPECT(!controls && !high && !low);
}

}

void testStrings() {
    testBasics();
    testSlices();
    testReplace();
    testSearch();
}

}
