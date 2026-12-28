#include "Utf8.h"

#include "Array.h"
#include "CodeUnits.h"
#include "Exceptions.h"
#include "RootScope.h"
#include "Vector.h"

namespace sora {

namespace {

constexpr uint32_t kMalformed = UINT32_MAX;
constexpr uint32_t kLastCodePoint = 0x10FFFF;

bool isTrail(uint8_t byte) { return (byte & 0xC0) == 0x80; }

uint32_t skipIncomplete(const uint8_t*& cursor, const uint8_t* end) {
    while (cursor < end && isTrail(*cursor)) ++cursor;
    return kMalformed;
}

uint32_t nextCodePoint(const uint8_t*& cursor, const uint8_t* end) {
    uint32_t lead = *cursor++;
    if (lead < 0x80) return lead;
    if (lead < 0xC0 || lead >= 0xF8) return kMalformed;
    if (cursor == end || !isTrail(*cursor)) return kMalformed;
    unsigned trails = lead < 0xE0 ? 1 : lead < 0xF0 ? 2 : 3;
    uint32_t codePoint = (lead & (0x3F >> trails)) << 6 | (*cursor & 0x3Fu);
    unsigned missing = (trails - 1) * 6;
    uint32_t first = codePoint << missing;
    uint32_t smallest = trails == 1 ? 0x80 : trails == 2 ? 0x800 : 0x10000;
    if (first < smallest || first > kLastCodePoint || (trails == 2 && first - 0xD800 < 0x800)) return kMalformed;
    auto* trail = cursor + 1;
    for (; --trails; ++trail) {
        if (trail == end || !isTrail(*trail)) return skipIncomplete(cursor, end);
        codePoint = codePoint << 6 | (*trail & 0x3Fu);
    }
    cursor = trail;
    return codePoint;
}

template <typename T>
void decode(const uint8_t* cursor, const uint8_t* end, T* target) {
    while (cursor < end) {
        auto prefix = asciiPrefix(cursor, static_cast<size_t>(end - cursor));
        if constexpr (sizeof(T) == 1) __builtin_memcpy(target, cursor, prefix);
        else widen(cursor, target, prefix);
        cursor += prefix;
        target += prefix;
        while (cursor < end && *cursor >= 0x80) {
            auto codePoint = nextCodePoint(cursor, end);
            if (codePoint == kMalformed) codePoint = kReplacementCharacter;
            if constexpr (sizeof(T) == 2) {
                if (codePoint > 0xFFFF) {
                    *target++ = static_cast<T>(0xD7C0 + (codePoint >> 10));
                    codePoint = 0xDC00 | (codePoint & 0x3FF);
                }
            }
            *target++ = static_cast<T>(codePoint);
        }
    }
}

size_t encodedSize(uint32_t unit) { return unit < 0x80 ? 1 : unit < 0x800 ? 2 : 3; }

size_t encodedSize(const uint8_t* units, size_t count) {
    size_t size = count;
    for (size_t index = 0; index < count; ++index) size += units[index] >> 7;
    return size;
}

size_t encodedSize(const char16_t* units, size_t count, bool isStrict) {
    size_t size = 0;
    for (size_t index = 0; index < count; ++index) {
        uint32_t unit = units[index];
        if (isHighSurrogate(unit) && index + 1 < count && isLowSurrogate(units[index + 1])) {
            size += 4;
            ++index;
        } else {
            if (isStrict && (unit & 0xF800) == 0xD800) sora_throw_character_coding_exception();
            size += encodedSize(unit);
        }
    }
    return size;
}

void encode(const uint8_t* units, size_t count, uint8_t* target) {
    for (size_t index = 0; index < count;) {
        auto prefix = asciiPrefix(units + index, count - index);
        __builtin_memcpy(target, units + index, prefix);
        target += prefix;
        index += prefix;
        for (; index < count && units[index] >= 0x80; ++index) {
            *target++ = static_cast<uint8_t>(0xC0 | units[index] >> 6);
            *target++ = units[index] & 0xBF;
        }
    }
}

void encode(const char16_t* units, size_t count, uint8_t* target) {
    for (size_t index = 0; index < count; ++index) {
        uint32_t unit = units[index];
        if (unit < 0x80) {
            *target++ = static_cast<uint8_t>(unit);
            continue;
        }
        if (unit < 0x800) {
            *target++ = static_cast<uint8_t>(0xC0 | unit >> 6);
        } else {
            if (isHighSurrogate(unit) && index + 1 < count && isLowSurrogate(units[index + 1])) {
                unit = ((unit - 0xD7C0) << 10) + (units[++index] & 0x3FFu);
                *target++ = static_cast<uint8_t>(0xF0 | unit >> 18);
                *target++ = static_cast<uint8_t>(0x80 | (unit >> 12 & 0x3F));
            } else {
                if ((unit & 0xF800) == 0xD800) unit = kReplacementCharacter;
                *target++ = static_cast<uint8_t>(0xE0 | unit >> 12);
            }
            *target++ = static_cast<uint8_t>(0x80 | (unit >> 6 & 0x3F));
        }
        *target++ = static_cast<uint8_t>(0x80 | (unit & 0x3F));
    }
}

Array* encodeUtf8(String* string, size_t start, size_t count, bool isStrict) {
    auto size = string->isWide ? encodedSize(string->wide() + start, count, isStrict) : encodedSize(string->narrow() + start, count);
    Object* source = string;
    RootScope scope(&source, 1);
    if (size > INT32_MAX) sora_throw_out_of_memory_error();
    auto* result = Array::create(sora_byte_array_type, static_cast<uint32_t>(size));
    string = static_cast<String*>(source);
    if (string->isWide) encode(string->wide() + start, count, result->elements<uint8_t>());
    else encode(string->narrow() + start, count, result->elements<uint8_t>());
    return result;
}

String* decodeArray(Array* array, int32_t start, int32_t count, bool isStrict) {
    return decodeUtf8(array, array->elements<uint8_t>() + start, static_cast<size_t>(count), isStrict);
}

}

size_t encodedUtf8Size(String* string) {
    size_t count = string->length();
    return string->isWide ? encodedSize(string->wide(), count, false) : encodedSize(string->narrow(), count);
}

void writeUtf8(String* string, uint8_t* target) {
    size_t count = string->length();
    if (string->isWide) encode(string->wide(), count, target);
    else encode(string->narrow(), count, target);
}

String* decodeUtf8(Object* owner, const uint8_t* bytes, size_t count, bool isStrict) {
    auto* end = bytes + count;
    size_t length = asciiPrefix(bytes, count);
    uint32_t seen = 0;
    for (auto* cursor = bytes + length; cursor < end; ++length) {
        auto codePoint = nextCodePoint(cursor, end);
        if (codePoint == kMalformed) {
            if (isStrict) sora_throw_character_coding_exception();
            codePoint = kReplacementCharacter;
        }
        seen |= codePoint;
        length += codePoint > 0xFFFF;
    }
    auto offset = bytes - reinterpret_cast<uint8_t*>(owner);
    RootScope scope(&owner, owner != nullptr);
    auto* result = String::create(length, seen > kLastNarrow);
    bytes = reinterpret_cast<uint8_t*>(owner) + offset;
    if (result->isWide) decode(bytes, bytes + count, result->wide());
    else decode(bytes, bytes + count, result->narrow());
    return result;
}

[[clang::no_builtin("strlen")]] String* decodeText(const char* text) {
    if (!text) return nullptr;
    size_t count = 0;
    while (text[count]) ++count;
    return decodeUtf8(nullptr, reinterpret_cast<const uint8_t*>(text), count, false);
}

}

extern "C" {

sora::String* Kotlin_ByteArray_unsafeStringFromUtf8(sora::Array* array, int32_t start, int32_t count) {
    return sora::decodeArray(array, start, count, false);
}

sora::String* Kotlin_ByteArray_unsafeStringFromUtf8OrThrow(sora::Array* array, int32_t start, int32_t count) {
    return sora::decodeArray(array, start, count, true);
}

sora::Array* Kotlin_String_unsafeStringToUtf8(sora::String* string, int32_t start, int32_t count) {
    return sora::encodeUtf8(string, static_cast<size_t>(start), static_cast<size_t>(count), false);
}

sora::Array* Kotlin_String_unsafeStringToUtf8OrThrow(sora::String* string, int32_t start, int32_t count) {
    return sora::encodeUtf8(string, static_cast<size_t>(start), static_cast<size_t>(count), true);
}

sora::String* Kotlin_CString_toKStringFromUtf8Impl(const char* text) { return sora::decodeText(text); }

}
