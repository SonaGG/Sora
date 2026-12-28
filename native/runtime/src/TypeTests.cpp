#include "Object.h"

extern "C" bool Kotlin_TypeInfo_isInstance(sora::Object* object, sora::TypeInfo* type) {
    auto id = object->typeInfo()->id;
    auto* ranges = type->instanceRanges();
    for (uint32_t index = 0; index < ranges[0]; ++index) {
        if (id >= ranges[1 + 2 * index] && id <= ranges[2 + 2 * index]) return true;
    }
    return false;
}
