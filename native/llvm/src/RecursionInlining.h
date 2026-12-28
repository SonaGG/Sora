#pragma once

#include "llvm/IR/PassManager.h"

namespace sora {

class RecursionInliningPass : public llvm::PassInfoMixin<RecursionInliningPass> {
public:
    llvm::PreservedAnalyses run(llvm::Module& module, llvm::ModuleAnalysisManager& analyses);
};

}
