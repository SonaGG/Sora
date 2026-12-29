#pragma once

#include "llvm/IR/PassManager.h"

namespace sora {

class CheckGroupingPass : public llvm::PassInfoMixin<CheckGroupingPass> {
public:
    explicit CheckGroupingPass(bool isLast) : isLast_(isLast) {}

    llvm::PreservedAnalyses run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses);

private:
    bool isLast_;
};

}
