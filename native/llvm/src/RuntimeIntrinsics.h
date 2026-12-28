#pragma once

#include "llvm/IR/Module.h"

namespace sora {

void expandRuntimeCalls(llvm::Module& module);

}
