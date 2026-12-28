#pragma once

#include <string>

#include "flint_llvm.h"
#include "llvm/Target/TargetMachine.h"

namespace flint {

void initializeTargets();
llvm::TargetMachine* targetMachine(const FlintOptions& options, std::string& error);

}
