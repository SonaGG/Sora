#pragma once

#include "ForeignMethod.h"
#include "Object.h"

namespace sora {

struct ObjectiveMethod {
    uint32_t selector;
    uint32_t encoding;
    uint32_t implementation;
    uint32_t isClassMethod;

    ForeignMethod resolve() const {
        return {inImage<const char>(selector), inImage<const char>(encoding), reinterpret_cast<IMP>(inImage<void>(implementation)), isClassMethod != 0};
    }
};

struct ObjectiveClass {
    Class cls;
    uint32_t name;
    uint32_t type;
    uint32_t protocolCount;
    uint32_t methodCount;
    ObjectiveMethod methods[];
};

static_assert(sizeof(ObjectiveMethod) == 16 && sizeof(ObjectiveClass) == 24);

}
