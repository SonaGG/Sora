#pragma once

#include "llvm/IR/PassManager.h"

namespace sora {

class KnownReferencesPass : public llvm::PassInfoMixin<KnownReferencesPass> {
public:
    llvm::PreservedAnalyses run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses);
    static bool isRequired() { return true; }
};

}
