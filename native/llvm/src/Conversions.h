#pragma once

#include "llvm/IR/PassManager.h"

namespace flint {

class ConversionPlacementPass : public llvm::PassInfoMixin<ConversionPlacementPass> {
public:
    llvm::PreservedAnalyses run(llvm::Function& function, llvm::FunctionAnalysisManager&);
    static bool isRequired() { return true; }
};

class ConversionLoweringPass : public llvm::PassInfoMixin<ConversionLoweringPass> {
public:
    explicit ConversionLoweringPass(unsigned shift) : shift_(shift) {}
    llvm::PreservedAnalyses run(llvm::Module& module, llvm::ModuleAnalysisManager&);
    static bool isRequired() { return true; }

private:
    unsigned shift_;
};

}
