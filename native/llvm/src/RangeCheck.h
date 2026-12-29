#pragma once

#include <optional>

#include "llvm/IR/Instructions.h"

namespace sora {

struct RangeCheck {
    llvm::BranchInst* branch;
    llvm::Value* index;
    llvm::Value* base;
    llvm::Value* length;
    int64_t offset;
    llvm::BasicBlock* inside;
    llvm::BasicBlock* outside;

    static std::optional<RangeCheck> of(llvm::BasicBlock& block);

    bool isBeside(const RangeCheck& other) const { return base == other.base && length == other.length; }
};

}
