#include "PollPlacement.h"

#include "AllocationChecks.h"
#include "Format.h"
#include "LoopPolls.h"
#include "llvm/ADT/SCCIterator.h"
#include "llvm/Analysis/CallGraph.h"
#include "llvm/IR/Dominators.h"
#include "llvm/IR/InstIterator.h"
#include "llvm/IR/IntrinsicInst.h"

namespace sora {

namespace {

using Members = llvm::SmallPtrSet<llvm::Function*, 8>;

Members reachableIndirectly(llvm::Module& module) {
    Members reached;
    llvm::SmallVector<llvm::Function*, 64> pending;
    auto reach = [&](llvm::Function* function) {
        if (function && !function->isDeclaration() && reached.insert(function).second) pending.push_back(function);
    };
    for (auto& function : module) {
        if (function.hasFnAttribute(kSharedName) || function.hasAddressTaken()) reach(&function);
    }
    while (!pending.empty()) {
        for (auto& instruction : llvm::instructions(*pending.pop_back_val())) {
            if (auto* call = llvm::dyn_cast<llvm::CallBase>(&instruction)) reach(call->getCalledFunction());
        }
    }
    return reached;
}

bool mayRecur(llvm::Function& function, llvm::Function* callee, const Members& members, const Members& indirect) {
    if (!callee) return indirect.contains(&function);
    return members.contains(callee) || callee->hasFnAttribute(kBackwardName);
}

llvm::BasicBlock* recursionPoint(llvm::Function& function, const Members& members, const Members& indirect, llvm::DominatorTree& dominators) {
    llvm::BasicBlock* point = nullptr;
    for (auto& instruction : llvm::instructions(function)) {
        auto* call = llvm::dyn_cast<llvm::CallBase>(&instruction);
        if (!call || llvm::isa<llvm::IntrinsicInst>(call) || !dominators.isReachableFromEntry(call->getParent())) continue;
        if (!mayRecur(function, call->getCalledFunction(), members, indirect)) continue;
        point = point ? dominators.findNearestCommonDominator(point, call->getParent()) : call->getParent();
    }
    return point;
}

llvm::SmallSetVector<llvm::BasicBlock*, 16> recursionPoints(llvm::Module& module, llvm::FunctionAnalysisManager& analyses) {
    llvm::CallGraph graph(module);
    auto indirect = reachableIndirectly(module);
    llvm::SmallSetVector<llvm::BasicBlock*, 16> points;
    for (auto component = llvm::scc_begin(&graph); !component.isAtEnd(); ++component) {
        Members members;
        for (auto* node : *component) {
            if (component.hasCycle() && node->getFunction()) members.insert(node->getFunction());
        }
        for (auto* node : *component) {
            auto* function = node->getFunction();
            if (!function || !function->hasGC() || function->isDeclaration()) continue;
            auto* point = recursionPoint(*function, members, indirect, analyses.getResult<llvm::DominatorTreeAnalysis>(*function));
            if (!point) continue;
            auto isReturn = [](llvm::BasicBlock* block) { return llvm::isa<llvm::ReturnInst>(block->getTerminator()); };
            if (AllocationChecks(*function).cover(&function->getEntryBlock(), isReturn, [](llvm::BasicBlock*) { return true; })) continue;
            points.insert(point);
        }
    }
    return points;
}

}

llvm::PreservedAnalyses PollPlacementPass::run(llvm::Module& module, llvm::ModuleAnalysisManager& analyses) {
    auto& functions = analyses.getResult<llvm::FunctionAnalysisManagerModuleProxy>(module).getManager();
    ThreadState state(module);
    auto points = recursionPoints(module, functions);
    std::vector<llvm::Function*> managed;
    for (auto& function : module) {
        if (function.hasGC() && !function.isDeclaration()) managed.push_back(&function);
    }
    for (auto* function : managed) {
        AllocationChecks checks(*function);
        for (auto* point : points) {
            if (point->getParent() == function) checks.add(point);
        }
        LoopPolls polls(state, functions.getResult<llvm::ScalarEvolutionAnalysis>(*function));
        polls.collect(functions.getResult<llvm::LoopAnalysis>(*function), [&](llvm::Loop& loop) {
            auto isLatch = [&](llvm::BasicBlock* block) { return loop.isLoopLatch(block); };
            return checks.cover(loop.getHeader(), isLatch, [&](llvm::BasicBlock* block) { return loop.contains(block); });
        });
        polls.place();
        functions.invalidate(*function, llvm::PreservedAnalyses::none());
    }
    for (auto* point : points) LoopPolls::poll(state, &*point->getFirstNonPHIOrDbgOrAlloca());
    return llvm::PreservedAnalyses::none();
}

}
