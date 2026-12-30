#pragma once

#include "llvm/IR/InstrTypes.h"
#include "llvm/IR/Module.h"
#include "llvm/IR/PassManager.h"

namespace sora {

void describeAllocations(llvm::Module& module);
void expandAllocations(llvm::Module& module);
void reportAllocations(llvm::Module& module);
bool isCallTo(const llvm::Value& value, llvm::StringRef name);
bool joinAllocations(llvm::Function& function);

class AllocationExpansionPass : public llvm::PassInfoMixin<AllocationExpansionPass> {
public:
    llvm::PreservedAnalyses run(llvm::Module& module, llvm::ModuleAnalysisManager&) {
        reportAllocations(module);
        expandAllocations(module);
        return llvm::PreservedAnalyses::none();
    }
};

class ScalarReplacementPass : public llvm::PassInfoMixin<ScalarReplacementPass> {
public:
    llvm::PreservedAnalyses run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses);
};

}
