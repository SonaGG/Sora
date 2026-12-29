#include "FailureOutlining.h"

#include "Format.h"
#include "llvm/ADT/PostOrderIterator.h"
#include "llvm/ADT/SetVector.h"
#include "llvm/IR/Dominators.h"
#include "llvm/IR/Instructions.h"
#include "llvm/IR/IntrinsicInst.h"
#include "llvm/Transforms/Utils/CodeExtractor.h"

namespace sora {

namespace {

constexpr unsigned kFewestCalls = 2;

using Blocks = llvm::SmallSetVector<llvm::BasicBlock*, 8>;

bool isRealCall(const llvm::Instruction& instruction) {
    auto* call = llvm::dyn_cast<llvm::CallInst>(&instruction);
    if (!call || llvm::isa<llvm::IntrinsicInst>(call)) return false;
    auto* callee = call->getCalledFunction();
    return !callee || (callee->getName() != kDecodeName && callee->getName() != kEncodeName);
}

Blocks failingBlocks(llvm::Function& function) {
    Blocks failing;
    for (auto* block : llvm::post_order(&function)) {
        auto* end = block->getTerminator();
        bool isBranch = llvm::isa<llvm::BranchInst, llvm::SwitchInst>(end);
        bool fails = isBranch && llvm::all_of(llvm::successors(block), [&](auto* next) { return failing.contains(next); });
        if (fails || llvm::isa<llvm::UnreachableInst>(end)) failing.insert(block);
    }
    return failing;
}

Blocks regionFrom(llvm::BasicBlock* start, const llvm::DominatorTree& dominators) {
    Blocks region;
    region.insert(start);
    for (size_t index = 0; index < region.size(); ++index) {
        for (auto* next : llvm::successors(region[index])) {
            if (!dominators.dominates(start, next)) return {};
            region.insert(next);
        }
    }
    return region;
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

llvm::DebugLoc failurePosition(const Blocks& region) {
    llvm::DebugLoc position;
    llvm::DebugLoc last;
    for (auto& instruction : *region.back()) {
        if (!isRealCall(instruction) || !instruction.getDebugLoc()) continue;
        position = last ? last : instruction.getDebugLoc();
        last = instruction.getDebugLoc();
    }
    return position;
}

void describe(llvm::Function& outlined, const llvm::Function& origin, llvm::DebugLoc position) {
    outlined.setName("fail:" + origin.getName());
    outlined.setSubprogram(nullptr);
    outlined.setGC(origin.getGC());
    outlined.removeFnAttr(kSharedName);
    outlined.removeFnAttr(kBackwardName);
    for (auto attribute : {llvm::Attribute::Cold, llvm::Attribute::NoInline, llvm::Attribute::NoReturn}) outlined.addFnAttr(attribute);
    for (auto& block : outlined) {
        for (auto& instruction : block) instruction.setDebugLoc({});
    }
    llvm::cast<llvm::CallInst>(outlined.user_back())->setDebugLoc(position);
}

void outlineFailures(llvm::Function& function) {
    llvm::DominatorTree dominators(function);
    auto failing = failingBlocks(function);
    llvm::SmallVector<Blocks, 4> regions;
    for (auto* block : failing) {
        bool isStart = block != &function.getEntryBlock() && llvm::all_of(llvm::predecessors(block), [&](auto* previous) { return !failing.contains(previous); });
        if (!isStart || block->isEHPad() || !dominators.isReachableFromEntry(block)) continue;
        auto region = regionFrom(block, dominators);
        if (callsIn(region) >= kFewestCalls) regions.push_back(std::move(region));
    }
    if (regions.empty()) return;
    llvm::CodeExtractorAnalysisCache cache(function);
    for (auto& region : regions) {
        llvm::CodeExtractor extractor(region.getArrayRef(), &dominators);
        if (!extractor.isEligible() || takesNarrowReferences(extractor)) continue;
        auto position = failurePosition(region);
        if (auto* outlined = extractor.extractCodeRegion(cache)) describe(*outlined, function, position);
    }
}

}

void outlineFailures(llvm::Module& module) {
    llvm::SmallVector<llvm::Function*, 64> functions;
    for (auto& function : module) {
        if (function.hasGC() && !function.isDeclaration() && !function.hasFnAttribute(llvm::Attribute::Cold)) functions.push_back(&function);
    }
    for (auto* function : functions) outlineFailures(*function);
}

}
