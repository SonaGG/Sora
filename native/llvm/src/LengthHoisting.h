#pragma once

#include "llvm/IR/PassManager.h"

namespace sora {

class LengthHoistingPass : public llvm::PassInfoMixin<LengthHoistingPass> {
public:
    llvm::PreservedAnalyses run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses);
};

}
