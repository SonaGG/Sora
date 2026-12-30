#pragma once

#include "llvm/IR/PassManager.h"

namespace sora {

class FieldHoistingPass : public llvm::PassInfoMixin<FieldHoistingPass> {
public:
    llvm::PreservedAnalyses run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses);
};

}
