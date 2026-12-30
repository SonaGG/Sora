#pragma once

#include <string>

#include "llvm/IR/Module.h"
#include "llvm/Target/TargetMachine.h"

namespace sora {

std::string optimize(llvm::Module& module, llvm::TargetMachine& machine, unsigned level, unsigned compressedShift, unsigned vectorLevel, bool collects);

}
