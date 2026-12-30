#include "CodeRegions.h"

#include "Format.h"
#include "llvm/ADT/PostOrderIterator.h"
#include "llvm/IR/IntrinsicInst.h"
#include "llvm/Transforms/Utils/CodeExtractor.h"

namespace sora {

bool isRealCall(const llvm::Instruction& instruction) {
    auto* call = llvm::dyn_cast<llvm::CallInst>(&instruction);
    if (!call || llvm::isa<llvm::IntrinsicInst>(call)) return false;
    auto* callee = call->getCalledFunction();
    return !callee || (callee->getName() != kDecodeName && callee->getName() != kEncodeName);
}

Blocks regionFrom(llvm::BasicBlock* start, const llvm::DominatorTree& dominators, const llvm::BasicBlock* end) {
    Blocks region;
    region.insert(start);
    for (size_t index = 0; index < region.size(); ++index) {
        for (auto* next : llvm::successors(region[index])) {
            if (next == end) continue;
            if (!dominators.dominates(start, next)) return {};
            region.insert(next);
        }
    }
    return region;
}

Blocks failingBlocks(llvm::Function& function, bool countsCaught) {
    Blocks failing;
    for (auto* block : llvm::post_order(&function)) {
        auto* end = block->getTerminator();
        bool isBranch = llvm::isa<llvm::BranchInst, llvm::SwitchInst>(end);
        bool fails = isBranch && llvm::all_of(llvm::successors(block), [&](auto* next) { return failing.contains(next); });
        if (auto* invoke = llvm::dyn_cast<llvm::InvokeInst>(end)) fails = countsCaught && failing.contains(invoke->getNormalDest());
        if (fails || llvm::isa<llvm::UnreachableInst>(end)) failing.insert(block);
    }
    return failing;
}

unsigned callsIn(const Blocks& region) {
    unsigned calls = 0;
    for (auto* block : region) calls += llvm::count_if(*block, isRealCall);
    return calls;
}

bool takesNarrowReferences(const llvm::CodeExtractor& extractor) {
    llvm::SetVector<llvm::Value*> inputs;
    llvm::SetVector<llvm::Value*> outputs;
    llvm::SetVector<llvm::Value*> allocations;
    extractor.findInputsOutputs(inputs, outputs, allocations);
    return llvm::any_of(inputs, [](auto* input) {
        auto* type = llvm::dyn_cast<llvm::PointerType>(input->getType());
        return type && type->getAddressSpace() == kNarrowAddressSpace;
    });
}

}
