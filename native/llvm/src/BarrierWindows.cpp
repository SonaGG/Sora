#include "BarrierWindows.h"

#include "Allocations.h"
#include "Format.h"
#include "SafepointVerifier.h"
#include "llvm/ADT/SmallPtrSet.h"
#include "llvm/IR/CFG.h"
#include "llvm/IR/Instructions.h"

namespace sora {

namespace {

bool opensBarrier(const llvm::Instruction& instruction) {
    auto* load = llvm::dyn_cast<llvm::LoadInst>(&instruction);
    return load && load->getOrdering() == llvm::AtomicOrdering::Monotonic && load->getType()->isIntegerTy(32);
}

bool closesBarriers(const llvm::Instruction& instruction) { return isCallTo(instruction, kNewName) || isSafepoint(instruction); }

}

llvm::SmallVector<llvm::Instruction*, 2> openBarriers(llvm::Instruction& point, llvm::ArrayRef<llvm::Instruction*> ownAddresses) {
    auto opensForeign = [&](llvm::Instruction& instruction) {
        return opensBarrier(instruction) && !llvm::is_contained(ownAddresses, llvm::getLoadStorePointerOperand(&instruction));
    };
    llvm::SmallVector<llvm::Instruction*, 2> barriers;
    llvm::SmallPtrSet<llvm::BasicBlock*, 16> visited;
    llvm::SmallVector<llvm::BasicBlock::reverse_iterator, 8> pending{std::next(point.getReverseIterator())};
    llvm::SmallVector<llvm::BasicBlock*, 8> blocks{point.getParent()};
    while (!pending.empty()) {
        auto cursor = pending.pop_back_val();
        auto* block = blocks.pop_back_val();
        while (cursor != block->rend() && !opensForeign(*cursor) && !closesBarriers(*cursor)) ++cursor;
        if (cursor != block->rend()) {
            if (opensForeign(*cursor)) barriers.push_back(&*cursor);
            continue;
        }
        for (auto* previous : llvm::predecessors(block)) {
            if (!visited.insert(previous).second) continue;
            pending.push_back(previous->rbegin());
            blocks.push_back(previous);
        }
    }
    return barriers;
}

}
