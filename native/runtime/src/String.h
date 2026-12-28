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

    static String* create(size_t length, bool isWide);
};

static_assert(sizeof(String) == 16);

}

extern "C" __attribute__((weak)) sora::TypeInfo sora_string_type;
extern "C" sora::Object* sora_allocate(sora::TypeInfo* type, uint32_t elementCount);
