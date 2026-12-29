#pragma once

#include "llvm/IR/PassManager.h"

namespace sora {

bool reuseFields(llvm::Function& function, llvm::FunctionAnalysisManager& analyses);

}
