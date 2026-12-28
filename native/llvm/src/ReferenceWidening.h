#pragma once

#include "llvm/ADT/DenseMap.h"
#include "llvm/ADT/SetVector.h"
#include "llvm/IR/Function.h"
#include "llvm/IR/Instructions.h"

namespace sora {

class ReferenceWidening {
public:
    ReferenceWidening(llvm::Function& function, llvm::Function* decode, llvm::Function* encode)
        : function_(function), decode_(decode), encode_(encode) {}

    void run();

private:
    void collect();
    void add(llvm::Value* value);
    llvm::Instruction* create(llvm::Instruction& narrow);
    void connect(llvm::Instruction& narrow);
    void replace(llvm::Instruction& narrow);
    llvm::Value* widen(llvm::Value* value);

    llvm::Function& function_;
    llvm::Function* decode_;
    llvm::Function* encode_;
    llvm::SmallSetVector<llvm::Instruction*, 16> narrow_;
    llvm::DenseMap<llvm::Value*, llvm::Value*> wide_;
};

llvm::BasicBlock::iterator insertionPointAfter(llvm::Value* value, llvm::Function& function);

}
