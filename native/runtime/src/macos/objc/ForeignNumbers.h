#pragma once

#include "KotlinKind.h"
#include "ObjectiveApi.h"

namespace sora {

Object* readNumber(id number);
Object* readBoolean(id number);
id toForeignNumber(Object* box, KotlinKind kind);

}
