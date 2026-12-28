#pragma once

#include <string>

#include "llvm/IR/Module.h"

namespace flint {

bool isSafepoint(const llvm::Instruction& instruction);
std::string verifySafepoints(llvm::Module& module);

}
