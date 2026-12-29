#pragma once

#include "Object.h"
#include "ObjectiveApi.h"

namespace sora {

inline void*& foreignWord(Object* object) {
    return *reinterpret_cast<void**>(reinterpret_cast<uint8_t*>(object) + object->typeInfo()->instanceSize - sizeof(void*));
}

inline id idOf(Object* object) { return static_cast<id>(foreignWord(object)); }

inline bool isTagged(id object) {
#ifdef __aarch64__
    return reinterpret_cast<intptr_t>(object) < 0;
#else
    return reinterpret_cast<uintptr_t>(object) & 1;
#endif
}

}
