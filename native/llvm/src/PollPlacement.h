#pragma once

#include "llvm/IR/PassManager.h"

namespace sora {

class PollPlacementPass : public llvm::PassInfoMixin<PollPlacementPass> {
public:
    llvm::PreservedAnalyses run(llvm::Module& module, llvm::ModuleAnalysisManager& analyses);
    static bool isRequired() { return true; }
};

}
