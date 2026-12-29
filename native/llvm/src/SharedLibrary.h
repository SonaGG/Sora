#pragma once

#include "llvm/IR/Module.h"

namespace sora {

void prepareSharedLibrary(llvm::Module& module);

}
