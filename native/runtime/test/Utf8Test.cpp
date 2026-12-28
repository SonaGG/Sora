#include "TestSupport.h"

extern "C" {

sora::String* Kotlin_ByteArray_unsafeStringFromUtf8(sora::Array* array, int32_t start, int32_t count);
sora::String* Kotlin_ByteArray_unsafeStringFromUtf8OrThrow(sora::Array* array, int32_t start, int32_t count);
sora::Array* Kotlin_String_unsafeStringToUtf8(sora::String* string, int32_t start, int32_t count);
sora::Array* Kotlin_String_unsafeStringToUtf8OrThrow(sora::String* string, int32_t start, int32_t count);
sora::String* Kotlin_CString_toKStringFromUtf8Impl(const uint8_t* text);

}

namespace sora::test {

namespace {

template <size_t N>
void checkMalformed(std::initializer_list<uint8_t> values, const char16_t (&expected)[N]) {
    Handle<Array> bytes(arrayOf<uint8_t>(sora_byte_array_type, values));
    auto count = static_cast<int32_t>(values.size());
    EXPECT(matches(Kotlin_ByteArray_unsafeStringFromUtf8(bytes, 0, count), expected));
    EXPECT(catching([&] { Kotlin_ByteArray_unsafeStringFromUtf8OrThrow(bytes, 0, count); }) == Thrown::kCharacterCoding);
}

template <size_t N>
void checkRoundTrip(const char16_t (&units)[N], std::initializer_list<uint8_t> encoded) {
    Handle<String> string(text(units));
    Handle<Array> bytes(Kotlin_String_unsafeStringToUtf8(string, 0, N - 1));
    EXPECT(contains<uint8_t>(bytes, encoded));
    EXPECT(contains<uint8_t>(Kotlin_String_unsafeStringToUtf8OrThrow(string, 0, N - 1), encoded));
    EXPECT(matches(Kotlin_ByteArray_unsafeStringFromUtf8OrThrow(bytes, 0, static_cast<int32_t>(bytes->count)), units));
}

void checkEveryCodePoint() {
    for (uint32_t first = 0; first < 0x110000; first += 4096) {
        char16_t units[8192];
        size_t length = 0;
        for (uint32_t codePoint = first; codePoint < first + 4096; ++codePoint) {
            if (codePoint >= 0xD800 && codePoint < 0xE000) continue;
            if (codePoint > 0xFFFF) {
                units[length++] = static_cast<char16_t>(0xD800 + ((codePoint - 0x10000) >> 10));
                units[length++] = static_cast<char16_t>(0xDC00 + (codePoint & 0x3FF));
            } else {
                units[length++] = static_cast<char16_t>(codePoint);
            }
        }
        auto count = static_cast<int32_t>(length);
        Handle<Array> bytes(Kotlin_String_unsafeStringToUtf8OrThrow(String::fromUnits(units, length), 0, count));
        auto* string = Kotlin_ByteArray_unsafeStringFromUtf8OrThrow(bytes, 0, static_cast<int32_t>(bytes->count));
        bool isSame = string->length() == length;
        for (size_t index = 0; isSame && index < length; ++index) isSame = string->at(index) == units[index];
        EXPECT(isSame);
    }
}

}

void testUtf8() {
    checkRoundTrip(u"", {});
    checkRoundTrip(u"ascii", {'a', 's', 'c', 'i', 'i'});
    checkRoundTrip(u"\u007F\u0080\u00FF", {0x7F, 0xC2, 0x80, 0xC3, 0xBF});
    checkRoundTrip(u"\u07FF\u0800\uFFFF", {0xDF, 0xBF, 0xE0, 0xA0, 0x80, 0xEF, 0xBF, 0xBF});
    checkRoundTrip(u"\U00010000a\U0010FFFF", {0xF0, 0x90, 0x80, 0x80, 'a', 0xF4, 0x8F, 0xBF, 0xBF});
    checkMalformed({0x80}, u"\uFFFD");
    checkMalformed({'a', 0xFF, 'b'}, u"a\uFFFDb");
    checkMalformed({0xC0, 0x80}, u"\uFFFD\uFFFD");
    checkMalformed({0xC3}, u"\uFFFD");
    checkMalformed({0xC3, 'a'}, u"\uFFFDa");
    checkMalformed({0xE4, 0xBD}, u"\uFFFD");
    checkMalformed({0xE4, 0xBD, 'a'}, u"\uFFFDa");
    checkMalformed({0xE0, 0x80, 0x80}, u"\uFFFD\uFFFD\uFFFD");
    checkMalformed({0xED, 0xA0, 0x80}, u"\uFFFD\uFFFD\uFFFD");
    checkMalformed({0xF0, 0x9F, 0x98}, u"\uFFFD");
    checkMalformed({0xF0, 0x9F, 0x98, 'a'}, u"\uFFFDa");
    checkMalformed({0xF0, 0x80, 0x80, 0x80}, u"\uFFFD\uFFFD\uFFFD\uFFFD");
    checkMalformed({0xF4, 0x90, 0x80, 0x80}, u"\uFFFD\uFFFD\uFFFD\uFFFD");
    checkMalformed({0xF8, 0x88, 0x80, 0x80, 0x80}, u"\uFFFD\uFFFD\uFFFD\uFFFD\uFFFD");
    Handle<String> lone(text(u"a\xD800z\xDC00\U0001F600"));
    EXPECT(contains<uint8_t>(Kotlin_String_unsafeStringToUtf8(lone, 0, 6),
                             {'a', 0xEF, 0xBF, 0xBD, 'z', 0xEF, 0xBF, 0xBD, 0xF0, 0x9F, 0x98, 0x80}));
    EXPECT(contains<uint8_t>(Kotlin_String_unsafeStringToUtf8(lone, 4, 1), {0xEF, 0xBF, 0xBD}));
    EXPECT(catching([&] { Kotlin_String_unsafeStringToUtf8OrThrow(lone, 0, 6); }) == Thrown::kCharacterCoding);
    EXPECT(catching([&] { Kotlin_String_unsafeStringToUtf8OrThrow(lone, 4, 1); }) == Thrown::kCharacterCoding);
    EXPECT(catching([&] { Kotlin_String_unsafeStringToUtf8OrThrow(lone, 4, 2); }) == Thrown::kNothing);
    Handle<Array> inner(arrayOf<uint8_t>(sora_byte_array_type, {0xC3, 0xA9, 'x', 0xC3, 0xA9}));
    EXPECT(matches(Kotlin_ByteArray_unsafeStringFromUtf8(inner, 1, 3), u"\uFFFDx\uFFFD"));
    EXPECT(matches(Kotlin_ByteArray_unsafeStringFromUtf8(inner, 3, 2), u"\u00E9"));
    EXPECT(Kotlin_CString_toKStringFromUtf8Impl(nullptr) == nullptr);
    EXPECT(matches(Kotlin_CString_toKStringFromUtf8Impl(reinterpret_cast<const uint8_t*>("caf\xC3\xA9")), u"caf\u00E9"));
    checkEveryCodePoint();
}

}
