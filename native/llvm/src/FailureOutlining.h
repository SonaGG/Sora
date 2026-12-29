#pragma once

#include "llvm/IR/Module.h"

namespace sora {

void outlineFailures(llvm::Module& module);

}
