#pragma once

#include <string>

#include "sora_llvm.h"
#include "llvm/Target/TargetMachine.h"

namespace sora {

void initializeTargets();
llvm::TargetMachine* targetMachine(const SoraOptions& options, bool sharesSlots, std::string& error);

}
