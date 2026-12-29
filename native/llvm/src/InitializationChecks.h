#pragma once

#include "llvm/IR/PassManager.h"

namespace sora {

class InitializationChecksPass : public llvm::PassInfoMixin<InitializationChecksPass> {
public:
    explicit InitializationChecksPass(bool peelsLoops) : peelsLoops_(peelsLoops) {}
    llvm::PreservedAnalyses run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses);

private:
    bool peelsLoops_;
};

}
