#pragma once

#include "llvm/IR/PassManager.h"

namespace sora {

class CheckGroupingPass : public llvm::PassInfoMixin<CheckGroupingPass> {
public:
    llvm::PreservedAnalyses run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses);
};

}
