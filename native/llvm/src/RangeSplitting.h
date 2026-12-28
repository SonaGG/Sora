#pragma once

#include "llvm/IR/PassManager.h"

namespace sora {

class RangeSplittingPass : public llvm::PassInfoMixin<RangeSplittingPass> {
public:
    llvm::PreservedAnalyses run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses);
};

}
