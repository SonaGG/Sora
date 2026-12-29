#include "InitializationChecks.h"

#include "AliasGroups.h"
#include "Format.h"
#include "llvm/ADT/PostOrderIterator.h"
#include "llvm/Analysis/AssumptionCache.h"
#include "llvm/Analysis/LoopInfo.h"
#include "llvm/Analysis/ScalarEvolution.h"
#include "llvm/IR/Dominators.h"
#include "llvm/IR/PatternMatch.h"
#include "llvm/Transforms/Scalar/GVN.h"
#include "llvm/Transforms/Scalar/SimplifyCFG.h"
#include "llvm/Transforms/Utils/LCSSA.h"
#include "llvm/Transforms/Utils/LoopPeel.h"
#include "llvm/Transforms/Utils/LoopSimplify.h"

namespace sora {

namespace {

constexpr unsigned kLargestLoop = 400;

struct Check {
    llvm::BranchInst* branch;
    const llvm::Value* flag;
    unsigned done;

    llvm::BasicBlock* completion() const { return branch->getSuccessor(done); }
};

using CompletedBlocks = llvm::DenseMap<const llvm::Value*, llvm::SmallVector<llvm::BasicBlock*, 2>>;

bool rejoins(llvm::BasicBlock* pending, const Check& check) {
    if (pending->getSinglePredecessor() != check.branch->getParent()) return false;
    auto* end = pending->getTerminator();
    if (auto* invoke = llvm::dyn_cast<llvm::InvokeInst>(end)) return invoke->getNormalDest() == check.completion();
    return end->getNumSuccessors() == 1 && end->getSuccessor(0) == check.completion();
}

std::optional<Check> checkIn(llvm::BasicBlock& block) {
    using namespace llvm::PatternMatch;
    auto* branch = llvm::dyn_cast<llvm::BranchInst>(block.getTerminator());
    if (!branch || !branch->isConditional()) return std::nullopt;
    llvm::CmpPredicate predicate;
    llvm::Value* state;
    if (!match(branch->getCondition(), m_ICmp(predicate, m_Value(state), m_One()))) return std::nullopt;
    auto* load = llvm::dyn_cast<llvm::LoadInst>(state);
    if (!load || !llvm::ICmpInst::isEquality(predicate) || !belongsTo(*load, kInitializationGroup)) return std::nullopt;
    return Check{branch, load->getPointerOperand(), predicate == llvm::CmpInst::ICMP_EQ ? 0u : 1u};
}

bool completes(const Check& check) {
    auto* completion = check.completion();
    auto* pending = check.branch->getSuccessor(1 - check.done);
    return completion != pending && completion->hasNPredecessors(2) && rejoins(pending, check);
}

bool removeRepeated(llvm::Function& function, const llvm::DominatorTree& dominators) {
    CompletedBlocks completed;
    bool changed = false;
    for (auto* block : llvm::ReversePostOrderTraversal<llvm::Function*>(&function)) {
        auto check = checkIn(*block);
        if (!check) continue;
        auto& completions = completed[check->flag];
        if (llvm::any_of(completions, [&](auto* completion) { return dominators.dominates(completion, block); })) {
            check->branch->setCondition(llvm::ConstantInt::getBool(function.getContext(), check->done == 0));
            changed = true;
        } else if (completes(*check)) {
            completions.push_back(check->completion());
        }
    }
    return changed;
}

bool isWorthPeeling(const llvm::Loop& loop, const llvm::DominatorTree& dominators) {
    auto* latch = loop.getLoopLatch();
    if (!loop.isInnermost() || !latch || !loop.getLoopPreheader() || !llvm::canPeel(&loop)) return false;
    size_t size = 0;
    bool repeats = false;
    for (auto* block : loop.blocks()) {
        size += block->size();
        auto check = checkIn(*block);
        repeats |= check && completes(*check) && dominators.dominates(check->completion(), latch);
    }
    return repeats && size <= kLargestLoop;
}

bool peelLoops(llvm::Function& function, llvm::FunctionAnalysisManager& analyses) {
    auto& loops = analyses.getResult<llvm::LoopAnalysis>(function);
    auto& dominators = analyses.getResult<llvm::DominatorTreeAnalysis>(function);
    auto& evolution = analyses.getResult<llvm::ScalarEvolutionAnalysis>(function);
    auto& assumptions = analyses.getResult<llvm::AssumptionAnalysis>(function);
    bool changed = false;
    for (auto* loop : loops.getLoopsInPreorder()) {
        if (!isWorthPeeling(*loop, dominators)) continue;
        llvm::ValueToValueMapTy copies;
        changed |= llvm::peelLoop(loop, 1, false, &loops, &evolution, dominators, &assumptions, true, copies);
    }
    return changed;
}

}

llvm::PreservedAnalyses InitializationChecksPass::run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses) {
    if (llvm::none_of(function, [](auto& block) { return checkIn(block).has_value(); })) return llvm::PreservedAnalyses::all();
    llvm::FunctionPassManager canonicalization;
    canonicalization.addPass(llvm::LoopSimplifyPass());
    canonicalization.addPass(llvm::LCSSAPass());
    if (peelsLoops_) analyses.invalidate(function, canonicalization.run(function, analyses));
    if (peelsLoops_ && peelLoops(function, analyses)) analyses.invalidate(function, llvm::PreservedAnalyses::none());
    if (!removeRepeated(function, analyses.getResult<llvm::DominatorTreeAnalysis>(function))) return llvm::PreservedAnalyses::none();
    analyses.invalidate(function, llvm::PreservedAnalyses::none());
    llvm::FunctionPassManager cleanup;
    cleanup.addPass(llvm::SimplifyCFGPass());
    cleanup.addPass(llvm::GVNPass());
    cleanup.run(function, analyses);
    return llvm::PreservedAnalyses::none();
}

}
