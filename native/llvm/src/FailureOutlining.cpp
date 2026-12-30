#include "FailureOutlining.h"

#include "CodeRegions.h"
#include "Format.h"
#include "llvm/ADT/PostOrderIterator.h"
#include "llvm/Transforms/Utils/CodeExtractor.h"

namespace sora {

namespace {

constexpr unsigned kFewestCalls = 2;
constexpr llvm::StringLiteral kThrowName = "sora_throw";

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

llvm::DebugLoc failurePosition(const Blocks& region) {
    llvm::DebugLoc position;
    for (auto& instruction : *region.back()) {
        if (!isRealCall(instruction) || !instruction.getDebugLoc()) continue;
        auto* callee = llvm::cast<llvm::CallInst>(instruction).getCalledFunction();
        bool isThrow = callee && callee->getName() == kThrowName;
        if (!isThrow || !position) position = instruction.getDebugLoc();
    }
    return position;
}

void describe(llvm::Function& outlined, const llvm::Function& origin, llvm::DebugLoc position) {
    outlined.setName("fail:" + origin.getName());
    outlined.setSubprogram(nullptr);
    outlined.setGC(origin.getGC());
    outlined.removeFnAttr(llvm::Attribute::AlwaysInline);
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
