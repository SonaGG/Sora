#pragma once

#include "llvm/IR/PassManager.h"

namespace sora {

class IndexRangesPass : public llvm::PassInfoMixin<IndexRangesPass> {
public:
    llvm::PreservedAnalyses run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses);
};

}
