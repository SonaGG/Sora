#include "AllocationChecks.h"

#include "llvm/IR/CFG.h"
#include "llvm/IR/InstIterator.h"
#include "llvm/IR/InstrTypes.h"

namespace sora {

namespace {

constexpr char kAllocate[] = "sora_allocate";

}

AllocationChecks::AllocationChecks(llvm::Function& function) {
    for (auto& instruction : llvm::instructions(function)) {
        auto* call = llvm::dyn_cast<llvm::CallBase>(&instruction);
        if (!call || !call->getCalledFunction() || call->getCalledFunction()->getName() != kAllocate) continue;
        blocks_.insert(call->getParent());
        if (auto* check = call->getParent()->getSinglePredecessor()) blocks_.insert(check);
    }
}

bool AllocationChecks::cover(llvm::BasicBlock* start, llvm::function_ref<bool(llvm::BasicBlock*)> isEnd,
                             llvm::function_ref<bool(llvm::BasicBlock*)> isInside) const {
    if (blocks_.empty()) return false;
    llvm::SmallPtrSet<llvm::BasicBlock*, 16> visited{start};
    llvm::SmallVector<llvm::BasicBlock*, 16> pending{start};
    while (!pending.empty()) {
        auto* block = pending.pop_back_val();
        if (blocks_.contains(block)) continue;
        if (isEnd(block)) return false;
        for (auto* successor : llvm::successors(block)) {
            if (isInside(successor) && visited.insert(successor).second) pending.push_back(successor);
        }
    }
    return true;
}

}
