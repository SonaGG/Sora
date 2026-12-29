#pragma once

#include "Object.h"

extern "C" {

extern __attribute__((weak)) sora::TypeInfo sora_foreign_object_type;
extern __attribute__((weak)) sora::TypeInfo sora_foreign_list_type;
extern __attribute__((weak)) sora::TypeInfo sora_foreign_mutable_list_type;
extern __attribute__((weak)) sora::TypeInfo sora_foreign_set_type;
extern __attribute__((weak)) sora::TypeInfo sora_foreign_map_type;
extern __attribute__((weak)) sora::TypeInfo sora_foreign_iterator_type;
extern __attribute__((weak)) sora::TypeInfo sora_foreign_weak_reference_type;

}
