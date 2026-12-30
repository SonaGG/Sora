#pragma once

#include "llvm/IR/PassManager.h"

namespace sora {

class ReferenceAnchorsPass : public llvm::PassInfoMixin<ReferenceAnchorsPass> {
public:
    llvm::PreservedAnalyses run(llvm::Function& function, llvm::FunctionAnalysisManager&);
    static bool isRequired() { return true; }
};

}
