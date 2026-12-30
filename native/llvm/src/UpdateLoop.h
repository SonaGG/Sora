#pragma once

#include <optional>

#include "llvm/Analysis/LoopInfo.h"
#include "llvm/Analysis/ScalarEvolution.h"
#include "llvm/IR/Dominators.h"
#include "llvm/IR/Instructions.h"

namespace sora {

constexpr char kProbedName[] = "sora.probed";

struct IndexCheck {
    llvm::BranchInst* branch;
    llvm::BasicBlock* inside;
    llvm::Value* index;
    llvm::Value* length;
    const llvm::SCEV* start;
    uint64_t step;
};

struct UpdateLoop {
    llvm::Loop* loop;
    llvm::PHINode* counter;
    llvm::Instruction* step;
    llvm::Value* limit;
    llvm::BasicBlock* exit;
    llvm::CmpInst::Predicate continues;
    llvm::LoadInst* old;
    llvm::StoreInst* store;
    llvm::SmallVector<IndexCheck, 2> checks;

    static std::optional<UpdateLoop> of(llvm::Loop& loop, llvm::ScalarEvolution& evolution, const llvm::DominatorTree& dominators);
};

}
