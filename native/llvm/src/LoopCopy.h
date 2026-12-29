#pragma once

#include "llvm/ADT/DenseMap.h"
#include "llvm/ADT/SetVector.h"
#include "llvm/Analysis/LoopInfo.h"
#include "llvm/IR/IRBuilder.h"
#include "llvm/Transforms/Utils/ValueMapper.h"

namespace sora {

class LoopCopy {
public:
    static std::optional<LoopCopy> of(llvm::Loop& loop);

    llvm::Function* build(const llvm::Twine& name) const;
    llvm::BasicBlock* call(llvm::Function& function) const;

    llvm::Loop& loop() const { return *loop_; }

private:
    explicit LoopCopy(llvm::Loop& loop) : loop_(&loop) {}

    bool collect();
    bool isInside(const llvm::Value* value) const;
    bool require(llvm::Value* value);
    bool assignSlots(llvm::BasicBlock& exit);
    llvm::Type* resultType() const;
    void leave(llvm::BasicBlock& exit, llvm::BasicBlock& copy, unsigned index, llvm::ValueToValueMapTy& values) const;

    llvm::Loop* loop_;
    llvm::SmallSetVector<llvm::Value*, 8> inputs_;
    llvm::SmallSetVector<llvm::Instruction*, 8> addresses_;
    llvm::SmallVector<llvm::BasicBlock*, 4> exits_;
    llvm::SmallVector<llvm::Type*, 4> slots_;
    llvm::DenseMap<const llvm::PHINode*, unsigned> slotOf_;
};

}
