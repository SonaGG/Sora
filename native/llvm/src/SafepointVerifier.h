#pragma once

#include <string>

#include "llvm/IR/Module.h"

namespace sora {

bool isSafepoint(const llvm::Instruction& instruction);
std::string verifySafepoints(llvm::Module& module);

}
