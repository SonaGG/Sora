#pragma once

#include "llvm/IR/Module.h"
#include "llvm/Target/TargetMachine.h"

namespace sora {

void lowerExchanges(llvm::Module& module, const llvm::TargetMachine& machine);

}
