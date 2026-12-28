#pragma once

#include "StackMap.h"
#include "Thread.h"

namespace sora {

using RootVisitor = void (*)(void* context, uintptr_t* slot);

void walkStack(const StackMapTable& table, const Thread& thread, RootVisitor visit, void* context);

}
