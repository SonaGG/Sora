#include "SafepointVerifier.h"

#include "Format.h"
#include "llvm/ADT/SmallPtrSet.h"
#include "llvm/IR/InstIterator.h"
#include "llvm/IR/InstrTypes.h"
#include "llvm/IR/IntrinsicInst.h"

namespace sora {

namespace {

bool crossesSafepoint(llvm::BasicBlock::reverse_iterator position, llvm::BasicBlock* block, const llvm::Value* value,
                      llvm::SmallPtrSetImpl<llvm::BasicBlock*>& visited) {
    llvm::SmallVector<std::pair<llvm::BasicBlock*, llvm::BasicBlock::reverse_iterator>> pending{{block, position}};
    while (!pending.empty()) {
        auto [current, cursor] = pending.pop_back_val();
        bool defined = false;
        for (; cursor != current->rend(); ++cursor) {
            if (&*cursor == value) {
                defined = true;
                break;
            }
            if (isSafepoint(*cursor)) return true;
        }
        if (defined) continue;
        for (auto* predecessor : llvm::predecessors(current)) {
            if (visited.insert(predecessor).second) pending.push_back({predecessor, predecessor->rbegin()});
        }
    }
    return false;
}

}

bool isSafepoint(const llvm::Instruction& instruction) {
    auto* call = llvm::dyn_cast<llvm::CallBase>(&instruction);
    if (!call || llvm::isa<llvm::IntrinsicInst>(call)) return false;
    return !call->hasFnAttr(kLeafName);
}

bool survivesSafepoint(const llvm::Value* value) {
    for (const auto& use : value->uses()) {
        auto* consumer = llvm::cast<llvm::Instruction>(use.getUser());
        llvm::SmallPtrSet<llvm::BasicBlock*, 16> visited;
        if (auto* phi = llvm::dyn_cast<llvm::PHINode>(consumer)) {
            auto* incoming = phi->getIncomingBlock(use);
            visited.insert(incoming);
            if (crossesSafepoint(incoming->rbegin(), incoming, value, visited)) return true;
            continue;
        }
        auto* block = consumer->getParent();
        if (crossesSafepoint(std::next(consumer->getReverseIterator()), block, value, visited)) return true;
    }
    return false;
}

bool isNarrowTuple(const llvm::Value* value) {
    auto* type = llvm::dyn_cast<llvm::StructType>(value->getType());
    return type && llvm::any_of(type->elements(), isNarrow);
}

bool isNarrow(const llvm::Type* type) { return type->isPointerTy() && type->getPointerAddressSpace() == kNarrowAddressSpace; }

std::string verifySafepoints(llvm::Module& module) {
    for (auto& function : module) {
        if (!function.hasGC()) continue;
        auto isLost = [](const llvm::Value& value) { return (isNarrow(value.getType()) || isNarrowTuple(&value)) && survivesSafepoint(&value); };
        if (llvm::any_of(function.args(), isLost) || llvm::any_of(llvm::instructions(function), isLost)) {
            return "compressed reference lives across a safepoint in " + function.getName().str();
        }
    }
    return {};
}

}
