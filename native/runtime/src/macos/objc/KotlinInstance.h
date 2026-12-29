#pragma once

#include "ClassBuilder.h"

namespace sora {

void addInstanceMethods(ClassBuilder& builder);
Object* instantiate(Class cls);

}
