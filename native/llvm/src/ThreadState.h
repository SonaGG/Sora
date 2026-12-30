#pragma once

#include "llvm/IR/IRBuilder.h"
#include "llvm/IR/Module.h"

namespace sora {

class ThreadState {
public:
    explicit ThreadState(llvm::Module& module) : module_(module) {}

    void leave(llvm::IRBuilder<>& builder);
    void enter(llvm::IRBuilder<>& builder);
    llvm::Value* field(llvm::IRBuilder<>& builder, unsigned offset);
    llvm::Value* ownedCells(llvm::IRBuilder<>& builder, unsigned index);
    llvm::Value* isStopping(llvm::IRBuilder<>& builder);
    llvm::FunctionCallee runtimeFunction(const char* name, llvm::ArrayRef<llvm::Type*> parameters = {}, bool isLeaf = true);

private:
    llvm::GlobalVariable* threadLocal(const char* name, unsigned words);
    llvm::GlobalVariable* stopFlag();
    llvm::Value* captureAnchor(llvm::IRBuilder<>& builder);

    llvm::Module& module_;
};

}
