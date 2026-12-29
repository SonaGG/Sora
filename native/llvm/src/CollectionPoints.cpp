#include "CollectionPoints.h"

#include "Allocations.h"
#include "Format.h"
#include "SafepointVerifier.h"
#include "llvm/ADT/DenseMap.h"
#include "llvm/ADT/SmallPtrSet.h"
#include "llvm/Analysis/ValueTracking.h"
#include "llvm/IR/CFG.h"
#include "llvm/IR/Instructions.h"
#include "llvm/IR/IntrinsicInst.h"

namespace sora {

namespace {

using Holders = llvm::SmallPtrSet<const llvm::Value*, 4>;

bool isManaged(const llvm::Value& pointer) { return pointer.getType()->getPointerAddressSpace() == kManagedAddressSpace; }

const llvm::Value* holderOf(const llvm::Value& address) { return llvm::getUnderlyingObject(&address, 0); }

const llvm::Value* checkedHolder(const llvm::Instruction& instruction) {
    auto* load = llvm::dyn_cast<llvm::LoadInst>(&instruction);
    if (!load || load->getOrdering() != llvm::AtomicOrdering::Monotonic || !load->getType()->isIntegerTy(32)) return nullptr;
    return isManaged(*load->getPointerOperand()) ? holderOf(*load->getPointerOperand()) : nullptr;
}

const llvm::Value* changedHolder(const llvm::Instruction& instruction) {
    const llvm::Value* address = nullptr;
    if (auto* store = llvm::dyn_cast<llvm::StoreInst>(&instruction)) {
        auto* value = store->getValueOperand();
        if (value->getType()->isPointerTy() && !llvm::isa<llvm::ConstantPointerNull>(value)) address = store->getPointerOperand();
    } else if (auto* exchange = llvm::dyn_cast<llvm::AtomicCmpXchgInst>(&instruction)) {
        address = exchange->getPointerOperand();
    } else if (auto* update = llvm::dyn_cast<llvm::AtomicRMWInst>(&instruction)) {
        address = update->getPointerOperand();
    }
    return address && isManaged(*address) ? holderOf(*address) : nullptr;
}

bool startsReservation(const llvm::Instruction& instruction) {
    auto* load = llvm::dyn_cast<llvm::LoadInst>(&instruction);
    if (!load || load->getOrdering() != llvm::AtomicOrdering::Monotonic || !load->getType()->isIntegerTy(64)) return false;
    auto* thread = llvm::dyn_cast<llvm::IntrinsicInst>(load->getPointerOperand());
    return thread && thread->getIntrinsicID() == llvm::Intrinsic::threadlocal_address;
}

bool endsReservation(const llvm::Instruction& instruction) {
    return llvm::isa<llvm::IntToPtrInst>(instruction) && isManaged(instruction);
}

bool mayCollect(const llvm::Instruction& instruction) {
    return isCallTo(instruction, kNewName) || startsReservation(instruction) || isSafepoint(instruction);
}

bool reach(llvm::DenseMap<llvm::BasicBlock*, Holders>& checked, llvm::BasicBlock* block, const Holders& holders) {
    auto [known, isNew] = checked.try_emplace(block, holders);
    if (isNew) return true;
    llvm::SmallVector<const llvm::Value*, 4> lost;
    for (auto* holder : known->second) {
        if (!holders.contains(holder)) lost.push_back(holder);
    }
    for (auto* holder : lost) known->second.erase(holder);
    return !lost.empty();
}

}

bool mayCollectAt(llvm::Instruction& point, const llvm::Value* created) {
    llvm::DenseMap<llvm::BasicBlock*, Holders> checked;
    llvm::SmallVector<llvm::BasicBlock*, 8> pending;
    auto follow = [&](llvm::BasicBlock* block, llvm::BasicBlock::iterator cursor, Holders holders) {
        if (created) holders.insert(created);
        for (; cursor != block->end(); ++cursor) {
            if (mayCollect(*cursor)) return true;
            if (endsReservation(*cursor)) return false;
            if (auto* holder = checkedHolder(*cursor)) holders.insert(holder);
            auto* changed = changedHolder(*cursor);
            if (changed && !holders.contains(changed)) return false;
        }
        for (auto* next : llvm::successors(block)) {
            if (reach(checked, next, holders)) pending.push_back(next);
        }
        return true;
    };
    if (!follow(point.getParent(), point.getIterator(), {})) return false;
    while (!pending.empty()) {
        auto* block = pending.pop_back_val();
        if (!follow(block, block->begin(), checked.lookup(block))) return false;
    }
    return true;
}

llvm::SmallVector<llvm::Instruction*, 2> boundariesBefore(llvm::Instruction& point) {
    llvm::SmallVector<llvm::Instruction*, 2> boundaries;
    llvm::SmallPtrSet<llvm::BasicBlock*, 16> visited;
    llvm::SmallVector<llvm::BasicBlock*, 8> pending;
    auto follow = [&](llvm::BasicBlock* block, llvm::BasicBlock::reverse_iterator cursor) {
        while (cursor != block->rend() && !checkedHolder(*cursor) && !mayCollect(*cursor)) ++cursor;
        if (cursor != block->rend()) return boundaries.push_back(&*cursor);
        for (auto* previous : llvm::predecessors(block)) {
            if (visited.insert(previous).second) pending.push_back(previous);
        }
    };
    follow(point.getParent(), std::next(point.getReverseIterator()));
    while (!pending.empty()) {
        auto* block = pending.pop_back_val();
        follow(block, block->rbegin());
    }
    return boundaries;
}

}
