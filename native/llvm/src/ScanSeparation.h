#pragma once

#include "llvm/IR/PassManager.h"

namespace sora {

struct ScanSeparationPass : llvm::PassInfoMixin<ScanSeparationPass> {
    llvm::PreservedAnalyses run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses);
};

}
