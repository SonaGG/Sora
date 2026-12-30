#pragma once

#include "llvm/IR/Module.h"

namespace sora {

void foldGlobalChecks(llvm::Module& module);

}
