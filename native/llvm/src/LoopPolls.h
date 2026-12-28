#pragma once

#include "ThreadState.h"
#include "llvm/Analysis/LoopInfo.h"
#include "llvm/Analysis/ScalarEvolution.h"

namespace sora {

class LoopPolls {
public:
    LoopPolls(ThreadState& state, llvm::ScalarEvolution& evolution) : state_(state), evolution_(evolution) {}

    using Covered = llvm::function_ref<bool(llvm::Loop&)>;

    void collect(llvm::LoopInfo& loops, Covered isCovered);
    void place();
    static void poll(ThreadState& state, llvm::Instruction* position);

private:
    struct CountedLatch {
        llvm::BranchInst* branch;
        llvm::ICmpInst* test;
        llvm::Value* next;
        llvm::Value* limit;
        llvm::Value* start;
        llvm::BasicBlock* header;
        llvm::BasicBlock* preheader;
        llvm::BasicBlock* exit;
        llvm::Value* step;
        bool isIncreasing;
        llvm::CmpInst::Predicate continues;
    };

    bool analyze(llvm::Loop& loop);
    void divide(const CountedLatch& latch);

    ThreadState& state_;
    llvm::ScalarEvolution& evolution_;
    std::vector<CountedLatch> counted_;
    std::vector<llvm::BasicBlock*> latches_;
};

}
