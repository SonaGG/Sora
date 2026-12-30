#pragma once

#include "llvm/IR/PassManager.h"

namespace sora {

class ChangeProbingPass : public llvm::PassInfoMixin<ChangeProbingPass> {
public:
    llvm::PreservedAnalyses run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses);
};

}
