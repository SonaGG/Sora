#pragma once

#include "StackMap.h"

namespace flint {

using RootVisitor = void (*)(void* context, uintptr_t* slot);

void walkStack(const StackMapTable& table, RootVisitor visit, void* context);

}
