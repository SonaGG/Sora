#pragma once

#include "llvm/IR/Module.h"

namespace sora {

void requireFrameTables(llvm::Module& module);

}
