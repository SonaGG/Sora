#pragma once

#include "llvm/IR/PassManager.h"

namespace sora {

class SteppedLoopsPass : public llvm::PassInfoMixin<SteppedLoopsPass> {
public:
    llvm::PreservedAnalyses run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses);
};

}
