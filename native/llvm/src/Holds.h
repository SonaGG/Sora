#pragma once

#include "llvm/IR/Module.h"

namespace sora {

void expandHolds(llvm::Module& module);

}
