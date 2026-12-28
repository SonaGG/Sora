#include "RangeSplitting.h"

#include "llvm/Analysis/LoopInfo.h"
#include "llvm/IR/Instructions.h"
#include "llvm/IR/IntrinsicInst.h"
#include "llvm/Transforms/Scalar/InductiveRangeCheckElimination.h"

namespace sora {

namespace {

constexpr char kClonedLoop[] = "loop_constrainer.loop.clone";
constexpr unsigned kLargestLoop = 128;

bool isWorthSplitting(const llvm::Loop& loop) {
    if (!loop.isInnermost() || !loop.getLoopLatch() || !loop.getLoopPreheader()) return false;
    unsigned size = 0;
    unsigned accesses = 0;
    bool leaves = false;
    for (auto* block : loop.blocks()) {
        size += block->size();
        for (auto& instruction : *block) {
            if (llvm::isa<llvm::CallBase>(instruction) && !llvm::isa<llvm::IntrinsicInst>(instruction)) return false;
            accesses += instruction.mayReadOrWriteMemory();
        }
        for (auto* successor : llvm::successors(block)) {
            leaves |= !loop.contains(successor) && llvm::isa<llvm::UnreachableInst>(successor->getTerminator());
        }
    }
    return leaves && accesses && size <= kLargestLoop;
}

}

llvm::PreservedAnalyses RangeSplittingPass::run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses) {
    auto& loops = analyses.getResult<llvm::LoopAnalysis>(function);
    llvm::SmallVector<llvm::Instruction*, 8> excluded;
    bool worthwhile = false;
    for (auto* loop : loops.getLoopsInPreorder()) {
        auto* latch = loop->getLoopLatch();
        if (isWorthSplitting(*loop)) worthwhile = true;
        else if (latch) excluded.push_back(latch->getTerminator());
    }
    if (!worthwhile) return llvm::PreservedAnalyses::all();
    auto* mark = llvm::MDNode::get(function.getContext(), {});
    for (auto* terminator : excluded) terminator->setMetadata(kClonedLoop, mark);
    auto preserved = llvm::IRCEPass().run(function, analyses);
    for (auto* terminator : excluded) terminator->setMetadata(kClonedLoop, nullptr);
    return preserved;
}

}
