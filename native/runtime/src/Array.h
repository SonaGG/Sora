#pragma once

#include "Object.h"

namespace sora {

struct Array : Object {
    uint32_t count;

    template <typename T>
    T* elements() {
        return reinterpret_cast<T*>(reinterpret_cast<uint8_t*>(this) + (sizeof(T) == 8 ? 16 : 12));
    }

    uint8_t* bytes() { return reinterpret_cast<uint8_t*>(this) + typeInfo()->instanceSize; }

    static Array* create(TypeInfo& type, uint32_t count);
    void store(uint32_t index, Object* value);
};

}

extern "C" {

extern __attribute__((weak)) sora::TypeInfo sora_array_type;
extern __attribute__((weak)) sora::TypeInfo sora_boolean_array_type;
extern __attribute__((weak)) sora::TypeInfo sora_byte_array_type;
extern __attribute__((weak)) sora::TypeInfo sora_char_array_type;
extern __attribute__((weak)) sora::TypeInfo sora_short_array_type;
extern __attribute__((weak)) sora::TypeInfo sora_int_array_type;
extern __attribute__((weak)) sora::TypeInfo sora_long_array_type;
extern __attribute__((weak)) sora::TypeInfo sora_float_array_type;
extern __attribute__((weak)) sora::TypeInfo sora_double_array_type;

sora::Object* sora_allocate(sora::TypeInfo* type, uint32_t elementCount);

}

namespace sora {

inline Array* Array::create(TypeInfo& type, uint32_t count) { return static_cast<Array*>(sora_allocate(&type, count)); }

}
