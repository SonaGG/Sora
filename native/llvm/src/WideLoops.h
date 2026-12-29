#pragma once

#include "llvm/IR/PassManager.h"

namespace sora {

class WideLoopsPass : public llvm::PassInfoMixin<WideLoopsPass> {
public:
    explicit WideLoopsPass(unsigned largestLevel) : largestLevel_(largestLevel) {}

    llvm::PreservedAnalyses run(llvm::Module& module, llvm::ModuleAnalysisManager& analyses);

private:
    unsigned largestLevel_;
};

}
