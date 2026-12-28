#include "CodeUnits.h"
#include "String.h"
#include "Vector.h"

namespace sora {

namespace {

constexpr size_t kNotFound = SIZE_MAX;

template <typename T>
constexpr size_t kStep = kVectorSize / sizeof(T);

template <typename T>
size_t firstIndex(const T* units, size_t index, size_t length, T unit) {
    auto needle = splat(unit);
    for (; index + kStep<T> <= length; index += kStep<T>) {
        auto mask = maskOf<T>(load<typename VectorOf<T>::Type>(units + index) == needle);
        if (mask) return index + static_cast<size_t>(__builtin_ctz(mask));
    }
    for (; index < length; ++index) {
        if (units[index] == unit) return index;
    }
    return kNotFound;
}

template <typename T>
size_t lastIndex(const T* units, size_t length, T unit) {
    auto needle = splat(unit);
    for (; length >= kStep<T>; length -= kStep<T>) {
        auto mask = maskOf<T>(load<typename VectorOf<T>::Type>(units + length - kStep<T>) == needle);
        if (mask) return length - kStep<T> + 31 - static_cast<size_t>(__builtin_clz(mask));
    }
    while (length--) {
        if (units[length] == unit) return length;
    }
    return kNotFound;
}

bool rangeEquals(String* left, size_t leftIndex, String* right, size_t rightIndex, size_t length) {
    if (left->isWide == right->isWide) {
        return !__builtin_memcmp(left->narrow() + (leftIndex << left->isWide), right->narrow() + (rightIndex << left->isWide),
                                 length << left->isWide);
    }
    auto* wide = left->isWide ? left->wide() + leftIndex : right->wide() + rightIndex;
    auto* narrow = left->isWide ? right->narrow() + rightIndex : left->narrow() + leftIndex;
    for (size_t index = 0; index < length; ++index) {
        if (wide[index] != narrow[index]) return false;
    }
    return true;
}

template <typename T>
size_t firstIndex(String* string, const T* units, size_t index, String* pattern) {
    size_t patternLength = pattern->length();
    size_t end = string->length() - patternLength + 1;
    auto first = static_cast<T>(pattern->at(0));
    auto last = static_cast<T>(pattern->at(patternLength - 1));
    auto firstNeedle = splat(first);
    auto lastNeedle = splat(last);
    for (; index + kStep<T> <= end; index += kStep<T>) {
        auto firsts = load<typename VectorOf<T>::Type>(units + index) == firstNeedle;
        auto lasts = load<typename VectorOf<T>::Type>(units + index + patternLength - 1) == lastNeedle;
        for (auto mask = maskOf<T>(firsts & lasts); mask; mask &= mask - 1) {
            auto candidate = index + static_cast<size_t>(__builtin_ctz(mask));
            if (rangeEquals(string, candidate, pattern, 0, patternLength)) return candidate;
        }
    }
    for (; index < end; ++index) {
        if (units[index] == first && rangeEquals(string, index, pattern, 0, patternLength)) return index;
    }
    return kNotFound;
}

}

}

extern "C" {

int32_t Kotlin_String_indexOfChar(sora::String* string, char16_t unit, int32_t fromIndex) {
    size_t from = fromIndex < 0 ? 0 : static_cast<size_t>(fromIndex);
    if (string->isWide) return static_cast<int32_t>(sora::firstIndex(string->wide(), from, string->length(), unit));
    if (unit > sora::kLastNarrow) return -1;
    return static_cast<int32_t>(sora::firstIndex(string->narrow(), from, string->length(), static_cast<uint8_t>(unit)));
}

int32_t Kotlin_String_lastIndexOfChar(sora::String* string, char16_t unit, int32_t fromIndex) {
    if (fromIndex < 0) return -1;
    size_t end = static_cast<size_t>(fromIndex) + 1;
    if (end > string->length()) end = string->length();
    if (string->isWide) return static_cast<int32_t>(sora::lastIndex(string->wide(), end, unit));
    if (unit > sora::kLastNarrow) return -1;
    return static_cast<int32_t>(sora::lastIndex(string->narrow(), end, static_cast<uint8_t>(unit)));
}

int32_t Kotlin_String_indexOfString(sora::String* string, sora::String* pattern, int32_t fromIndex) {
    size_t length = string->length();
    size_t patternLength = pattern->length();
    size_t from = fromIndex < 0 ? 0 : static_cast<size_t>(fromIndex);
    if (from > length) from = length;
    if (!patternLength) return static_cast<int32_t>(from);
    if (patternLength > length - from || (pattern->isWide && !string->isWide)) return -1;
    if (string->isWide) return static_cast<int32_t>(sora::firstIndex(string, string->wide(), from, pattern));
    return static_cast<int32_t>(sora::firstIndex(string, string->narrow(), from, pattern));
}

bool Kotlin_String_unsafeRangeEquals(sora::String* string, int32_t offset, sora::String* other, int32_t otherOffset, int32_t length) {
    return sora::rangeEquals(string, static_cast<size_t>(offset), other, static_cast<size_t>(otherOffset), static_cast<size_t>(length));
}

}
