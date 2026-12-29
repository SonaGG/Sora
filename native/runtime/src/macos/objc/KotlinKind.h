#pragma once

#include "Object.h"

namespace sora {

enum class KotlinKind : uint32_t {
    kUnknown,
    kObject,
    kString,
    kBoolean,
    kChar,
    kByte,
    kShort,
    kInt,
    kLong,
    kFloat,
    kDouble,
    kUByte,
    kUShort,
    kUInt,
    kULong,
    kMutableList,
    kList,
    kMutableSet,
    kSet,
    kMutableMap,
    kMap,
};

KotlinKind kindOf(Object* object);

}
