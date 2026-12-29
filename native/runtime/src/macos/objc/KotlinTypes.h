#pragma once

#include "Object.h"

extern "C" {

extern __attribute__((weak)) sora::TypeInfo sora_boolean_type;
extern __attribute__((weak)) sora::TypeInfo sora_char_type;
extern __attribute__((weak)) sora::TypeInfo sora_byte_type;
extern __attribute__((weak)) sora::TypeInfo sora_short_type;
extern __attribute__((weak)) sora::TypeInfo sora_int_type;
extern __attribute__((weak)) sora::TypeInfo sora_long_type;
extern __attribute__((weak)) sora::TypeInfo sora_float_type;
extern __attribute__((weak)) sora::TypeInfo sora_double_type;
extern __attribute__((weak)) sora::TypeInfo sora_ubyte_type;
extern __attribute__((weak)) sora::TypeInfo sora_ushort_type;
extern __attribute__((weak)) sora::TypeInfo sora_uint_type;
extern __attribute__((weak)) sora::TypeInfo sora_ulong_type;

extern __attribute__((weak)) sora::TypeInfo sora_list_type;
extern __attribute__((weak)) sora::TypeInfo sora_mutable_list_type;
extern __attribute__((weak)) sora::TypeInfo sora_set_type;
extern __attribute__((weak)) sora::TypeInfo sora_mutable_set_type;
extern __attribute__((weak)) sora::TypeInfo sora_map_type;
extern __attribute__((weak)) sora::TypeInfo sora_mutable_map_type;

}
