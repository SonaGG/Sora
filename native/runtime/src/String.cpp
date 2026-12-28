#include "String.h"

#include "Heap.h"
#include "Platform.h"
#include "RootScope.h"

namespace sora {

String* String::create(size_t length, bool isWide) {
    if (length > (UINT32_MAX >> 2)) fail("a string is too long");
    auto* string = static_cast<String*>(sora_allocate(&sora_string_type, static_cast<uint32_t>(length << isWide)));
    string->isWide = isWide;
    return string;
}

namespace {

String* decimal(int64_t value) {
    uint8_t digits[20];
    auto* cursor = digits + sizeof(digits);
    auto magnitude = value < 0 ? 0 - static_cast<uint64_t>(value) : static_cast<uint64_t>(value);
    do *--cursor = static_cast<uint8_t>('0' + magnitude % 10);
    while (magnitude /= 10);
    if (value < 0) *--cursor = '-';
    auto length = static_cast<size_t>(digits + sizeof(digits) - cursor);
    auto* result = String::create(length, false);
    __builtin_memcpy(result->narrow(), cursor, length);
    return result;
}

void copy(String* source, String* target, size_t position) {
    if (source->isWide == target->isWide) {
        __builtin_memcpy(target->narrow() + (position << target->isWide), source->narrow(), source->byteCount);
        return;
    }
    for (size_t index = 0; index < source->length(); ++index) target->wide()[position + index] = source->narrow()[index];
}

}

}

extern "C" {

int32_t Kotlin_Any_hashCode(sora::Object* object) { return static_cast<int32_t>(sora::heap.identityHash(object)); }

sora::String* sora_object_to_string(sora::Object* object) {
    auto* name = reinterpret_cast<sora::String*>(static_cast<uintptr_t>(object->typeInfo()->name));
    uint8_t digits[9];
    auto* cursor = digits + sizeof(digits);
    auto hash = sora::heap.identityHash(object);
    do *--cursor = static_cast<uint8_t>("0123456789abcdef"[hash & 15]);
    while (hash >>= 4);
    *--cursor = '@';
    auto digitCount = static_cast<size_t>(digits + sizeof(digits) - cursor);
    auto* result = sora::String::create(name->length() + digitCount, name->isWide);
    sora::copy(name, result, 0);
    for (size_t index = 0; index < digitCount; ++index) result->set(name->length() + index, cursor[index]);
    return result;
}

sora::String* Kotlin_Byte_toString(int8_t value) { return sora::decimal(value); }

sora::String* Kotlin_Short_toString(int16_t value) { return sora::decimal(value); }

sora::String* Kotlin_Int_toString(int32_t value) { return sora::decimal(value); }

sora::String* Kotlin_Long_toString(int64_t value) { return sora::decimal(value); }

sora::String* Kotlin_Char_toString(char16_t value) {
    auto* result = sora::String::create(1, value > 0xFF);
    if (result->isWide) result->wide()[0] = value;
    else result->narrow()[0] = static_cast<uint8_t>(value);
    return result;
}

int32_t Kotlin_String_getStringLength(sora::String* string) { return static_cast<int32_t>(string->length()); }

char16_t Kotlin_String_get(sora::String* string, int32_t index) {
    if (static_cast<uint32_t>(index) >= string->length()) sora::fail("string index is out of bounds");
    return string->at(static_cast<uint32_t>(index));
}

int32_t Kotlin_String_hashCode(sora::String* string) {
    uint32_t hash = 0;
    for (size_t index = 0; index < string->length(); ++index) hash = hash * 31 + string->at(index);
    return static_cast<int32_t>(hash);
}

bool Kotlin_String_equals(sora::String* string, sora::Object* other) {
    if (string == other) return true;
    if (!other || other->type != string->type) return false;
    auto* right = static_cast<sora::String*>(other);
    return string->isWide == right->isWide && string->byteCount == right->byteCount &&
           !__builtin_memcmp(string->narrow(), right->narrow(), string->byteCount);
}

int32_t Kotlin_String_compareTo(sora::String* left, sora::String* right) {
    size_t leftLength = left->length();
    size_t rightLength = right->length();
    size_t shared = leftLength < rightLength ? leftLength : rightLength;
    for (size_t index = 0; index < shared; ++index) {
        if (left->at(index) != right->at(index)) return left->at(index) < right->at(index) ? -1 : 1;
    }
    return leftLength == rightLength ? 0 : leftLength < rightLength ? -1 : 1;
}

sora::String* Kotlin_String_plusImpl(sora::String* left, sora::String* right) {
    if (!right->byteCount) return left;
    if (!left->byteCount) return right;
    sora::Object* operands[] = {left, right};
    sora::RootScope scope(operands, 2);
    auto* result = sora::String::create(left->length() + right->length(), left->isWide || right->isWide);
    left = static_cast<sora::String*>(operands[0]);
    sora::copy(left, result, 0);
    sora::copy(static_cast<sora::String*>(operands[1]), result, left->length());
    return result;
}

}
