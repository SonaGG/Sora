#pragma once

#include "Object.h"

extern "C" {

[[gnu::weak]] sora::Object* sora_equals(sora::Object* left, sora::Object* right, bool* result);
[[gnu::weak]] sora::Object* sora_hash_code(sora::Object* object, int32_t* result);
[[gnu::weak]] sora::Object* sora_to_string(sora::Object* object, sora::Object** result);

[[noreturn, gnu::cold]] void Kotlin_ObjCExport_trapOnUndeclaredException(sora::Object* exception);

}

namespace sora {

inline void complete(Object* failure) {
    if (failure) Kotlin_ObjCExport_trapOnUndeclaredException(failure);
}

}
