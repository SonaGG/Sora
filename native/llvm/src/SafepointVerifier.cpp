#include "SafepointVerifier.h"

#include "Format.h"
#include "llvm/ADT/SetVector.h"
#include "llvm/IR/InstrTypes.h"
#include "llvm/IR/IntrinsicInst.h"

namespace flint {

namespace {

using Values = llvm::SmallSetVector<llvm::Value*, 16>;

bool forwards(const llvm::Value* value) { return llvm::isa<llvm::PHINode, llvm::SelectInst, llvm::FreezeInst>(value); }

void collectSources(llvm::Function& function, llvm::Function* decode, Values& narrow) {
    if (!decode) return;
    for (auto* user : decode->users()) {
        auto* call = llvm::cast<llvm::CallInst>(user);
        if (call->getFunction() == &function) narrow.insert(call->getArgOperand(0));
    }
    for (size_t index = 0; index < narrow.size(); ++index) {
        auto* value = narrow[index];
        if (!forwards(value)) continue;
        for (auto& operand : llvm::cast<llvm::User>(value)->operands()) {
            if (operand->getType()->isIntegerTy(32) && !llvm::isa<llvm::Constant>(operand)) narrow.insert(operand);
        }
    }
}

void collectEncodes(llvm::Function& function, llvm::Function* encode, Values& narrow) {
    if (!encode) return;
    for (auto* user : encode->users()) {
        if (llvm::cast<llvm::Instruction>(user)->getFunction() == &function) narrow.insert(user);
    }
}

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

}

bool isSafepoint(const llvm::Instruction& instruction) {
    auto* call = llvm::dyn_cast<llvm::CallBase>(&instruction);
    if (!call || llvm::isa<llvm::IntrinsicInst>(call)) return false;
    return !call->hasFnAttr("gc-leaf-function");
}

std::string verifySafepoints(llvm::Module& module) {
    auto* decode = module.getFunction(kDecodeName);
    auto* encode = module.getFunction(kEncodeName);
    for (auto& function : module) {
        if (!function.hasGC()) continue;
        Values narrow;
        collectSources(function, decode, narrow);
        collectEncodes(function, encode, narrow);
        for (auto* value : narrow) {
            if (survivesSafepoint(value)) return "compressed reference lives across a safepoint in " + function.getName().str();
        }
    }
    return {};
}

}
