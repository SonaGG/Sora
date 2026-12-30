#pragma once

#include "llvm/IR/Function.h"

namespace sora {

bool readCachedBoxes(llvm::Function& function);

}
