#include "Array.h"
#include "CodeUnits.h"
#include "Decimal.h"
#include "Exceptions.h"
#include "RootScope.h"
#include "String.h"
#include "Vector.h"

namespace sora {

String* String::fromBytes(const uint8_t* bytes, size_t length) {
    auto* result = create(length, false);
    __builtin_memcpy(result->narrow(), bytes, length);
    return result;
}

String* String::fromUnits(const char16_t* units, size_t length) {
    bool isWide = !fitsNarrow(units, length);
    auto* result = create(length, isWide);
    if (isWide) __builtin_memcpy(result->wide(), units, length * sizeof(char16_t));
    else sora::narrow(units, result->narrow(), length);
    return result;
}

String* String::slice(Object* owner, size_t offset, size_t length, bool isWide) {
    auto* data = reinterpret_cast<uint8_t*>(owner) + offset;
    bool narrows = isWide && fitsNarrow(reinterpret_cast<char16_t*>(data), length);
    RootScope scope(&owner, 1);
    auto* result = create(length, isWide && !narrows);
    data = reinterpret_cast<uint8_t*>(owner) + offset;
    if (narrows) sora::narrow(reinterpret_cast<char16_t*>(data), result->narrow(), length);
    else __builtin_memcpy(result->narrow(), data, length << isWide);
    return result;
}

namespace {

void copyUnits(String* source, size_t start, char16_t* target, size_t count) {
    if (source->isWide) __builtin_memcpy(target, source->wide() + start, count * sizeof(char16_t));
    else widen(source->narrow() + start, target, count);
}

template <typename S, typename T>
void replaceUnits(const S* source, T* target, size_t count, char16_t before, char16_t after) {
    size_t index = 0;
    if constexpr (sizeof(S) == sizeof(T)) {
        constexpr size_t step = kVectorSize / sizeof(S);
        auto needle = splat(static_cast<S>(before));
        auto replacement = splat(static_cast<S>(after));
        for (; index + step <= count; index += step) {
            auto units = load<typename VectorOf<S>::Type>(source + index);
            store(target + index, units == needle ? replacement : units);
        }
    }
    for (; index < count; ++index) target[index] = static_cast<T>(source[index] == before ? after : source[index]);
}

bool fitsNarrowReplaced(const char16_t* units, size_t count, char16_t before, char16_t after) {
    for (size_t index = 0; index < count; ++index) {
        if ((units[index] == before ? after : units[index]) > kLastNarrow) return false;
    }
    return true;
}

}

}

extern "C" {

int32_t Kotlin_String_indexOfChar(sora::String* string, char16_t unit, int32_t fromIndex);

sora::String* Kotlin_String_subSequence(sora::String* string, int32_t startIndex, int32_t endIndex) {
    size_t length = string->length();
    if (startIndex < 0 || startIndex > endIndex || static_cast<uint32_t>(endIndex) > length) {
        sora_throw_array_index_out_of_bounds_exception();
    }
    auto start = static_cast<size_t>(startIndex);
    auto size = static_cast<size_t>(endIndex) - start;
    if (size == length) return string;
    return sora::String::slice(string, sizeof(sora::String) + (start << string->isWide), size, string->isWide);
}

sora::String* Kotlin_String_unsafeStringFromCharArray(sora::Array* array, int32_t start, int32_t size) {
    auto offset = reinterpret_cast<uint8_t*>(array->elements<char16_t>() + start) - reinterpret_cast<uint8_t*>(array);
    return sora::String::slice(array, static_cast<size_t>(offset), static_cast<size_t>(size), true);
}

sora::Array* Kotlin_String_toCharArray(sora::String* string, sora::Array* target, int32_t offset, int32_t start, int32_t size) {
    sora::copyUnits(string, static_cast<size_t>(start), target->elements<char16_t>() + offset, static_cast<size_t>(size));
    return target;
}

int32_t Kotlin_StringBuilder_insertString(sora::Array* target, int32_t offset, sora::String* string, int32_t start, int32_t size) {
    sora::copyUnits(string, static_cast<size_t>(start), target->elements<char16_t>() + offset, static_cast<size_t>(size));
    return size;
}

int32_t Kotlin_StringBuilder_insertInt(sora::Array* target, int32_t offset, int32_t value) {
    uint8_t digits[sora::kMaximumDecimalLength];
    auto* cursor = sora::writeDecimal(value, digits + sizeof(digits));
    auto size = static_cast<size_t>(digits + sizeof(digits) - cursor);
    auto* units = target->elements<char16_t>() + offset;
    for (size_t index = 0; index < size; ++index) units[index] = cursor[index];
    return static_cast<int32_t>(size);
}

sora::String* Kotlin_String_replace(sora::String* string, char16_t before, char16_t after) {
    if (before == after || Kotlin_String_indexOfChar(string, before, 0) < 0) return string;
    size_t length = string->length();
    bool isWide = string->isWide ? !sora::fitsNarrowReplaced(string->wide(), length, before, after) : after > sora::kLastNarrow;
    sora::Object* source = string;
    sora::RootScope scope(&source, 1);
    auto* result = sora::String::create(length, isWide);
    string = static_cast<sora::String*>(source);
    if (string->isWide) {
        if (isWide) sora::replaceUnits(string->wide(), result->wide(), length, before, after);
        else sora::replaceUnits(string->wide(), result->narrow(), length, before, after);
    } else {
        if (isWide) sora::replaceUnits(string->narrow(), result->wide(), length, before, after);
        else sora::replaceUnits(string->narrow(), result->narrow(), length, before, after);
    }
    return result;
}

}
