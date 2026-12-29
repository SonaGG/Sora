#pragma once

#include "llvm/IR/Module.h"

namespace sora {

bool needsSharedSlots(const llvm::Module& module);

}
