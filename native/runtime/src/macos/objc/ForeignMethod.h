#pragma once

#include "ObjectiveApi.h"

namespace sora {

struct ForeignMethod {
    const char* selector;
    const char* encoding;
    IMP implementation;
    bool isClassMethod;
};

}
