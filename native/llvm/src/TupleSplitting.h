#pragma once

#include "llvm/ADT/DenseMap.h"
#include "llvm/ADT/SmallVector.h"
#include "llvm/IR/Function.h"
#include "llvm/IR/Instructions.h"
#include "llvm/IR/ValueHandle.h"

namespace sora {

class TupleSplitting {
public:
    explicit TupleSplitting(llvm::Function& function) : function_(function) {}

    bool run();

private:
    void replace(llvm::Instruction& tuple);
    void rebuild(llvm::Use& use);
    llvm::Value* part(llvm::Value* tuple, unsigned index);

    llvm::Function& function_;
    llvm::DenseMap<std::pair<llvm::Value*, unsigned>, llvm::WeakTrackingVH> parts_;
};

}
