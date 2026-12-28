#pragma once

#include "Object.h"

namespace sora {

struct String : Object {
    uint32_t byteCount;
    uint32_t isWide;

    size_t length() const { return byteCount >> isWide; }
    uint8_t* narrow() { return reinterpret_cast<uint8_t*>(this + 1); }
    char16_t* wide() { return reinterpret_cast<char16_t*>(this + 1); }
    char16_t at(size_t index) { return isWide ? wide()[index] : narrow()[index]; }

    void set(size_t index, char16_t unit) {
        if (isWide) wide()[index] = unit;
        else narrow()[index] = static_cast<uint8_t>(unit);
    }

    static String* create(size_t length, bool isWide);
    static String* fromBytes(const uint8_t* bytes, size_t length);
    static String* fromUnits(const char16_t* units, size_t length);
    static String* slice(Object* owner, size_t offset, size_t length, bool isWide);
};

static_assert(sizeof(String) == 16);

}

extern "C" __attribute__((weak)) sora::TypeInfo sora_string_type;
extern "C" sora::Object* sora_allocate(sora::TypeInfo* type, uint32_t elementCount);
