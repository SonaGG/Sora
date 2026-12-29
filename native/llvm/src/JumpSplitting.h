#pragma once

#include "llvm/IR/PassManager.h"

namespace sora {

class JumpSplittingPass : public llvm::PassInfoMixin<JumpSplittingPass> {
public:
    llvm::PreservedAnalyses run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses);
};

}
