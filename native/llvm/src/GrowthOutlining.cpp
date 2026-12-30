#include "GrowthOutlining.h"

#include "AliasGroups.h"
#include "CodeRegions.h"
#include "Format.h"
#include "llvm/Transforms/Utils/CodeExtractor.h"

namespace sora {

namespace {

constexpr unsigned kLargestFunction = 400;

struct Growth {
    Blocks region;
    llvm::DebugLoc position;
};

bool isLength(const llvm::Value* value) {
    auto* load = llvm::dyn_cast<llvm::LoadInst>(value);
    return load && belongsTo(*load, kLengthGroup);
}

bool storesReference(const llvm::BasicBlock& block) {
    return llvm::any_of(block, [](auto& instruction) {
        auto* store = llvm::dyn_cast<llvm::StoreInst>(&instruction);
        auto* type = store ? llvm::dyn_cast<llvm::PointerType>(store->getValueOperand()->getType()) : nullptr;
        return type && (type->getAddressSpace() == kNarrowAddressSpace || type->getAddressSpace() == kManagedAddressSpace);
    });
}

bool growsArrays(const llvm::Function* function) {
    if (!function || function->isDeclaration() || !function->hasGC() || function->getInstructionCount() > kLargestFunction) return false;
    bool stores = llvm::any_of(*function, storesReference);
    return stores && llvm::any_of(*function, [](auto& block) { return llvm::any_of(block, isRealCall); });
}

void keepApart(const Blocks& region) {
    for (auto* block : region) {
        for (auto& instruction : *block) {
            auto* call = llvm::dyn_cast<llvm::CallInst>(&instruction);
            if (!call || !growsArrays(call->getCalledFunction()) || call->getCalledFunction()->hasFnAttribute(llvm::Attribute::AlwaysInline)) continue;
            call->setIsNoInline();
            call->addFnAttr(llvm::Attribute::Cold);
        }
    }
}

bool growsWhen(const llvm::BranchInst& branch, bool condition) {
    auto* test = llvm::dyn_cast<llvm::ICmpInst>(branch.getCondition());
    if (!test || isLength(test->getOperand(0)) == isLength(test->getOperand(1))) return false;
    auto predicate = condition ? test->getPredicate() : test->getInversePredicate();
    if (isLength(test->getOperand(0))) predicate = llvm::CmpInst::getSwappedPredicate(predicate);
    return predicate == llvm::CmpInst::ICMP_SGE || predicate == llvm::CmpInst::ICMP_SGT || predicate == llvm::CmpInst::ICMP_EQ;
}

llvm::DebugLoc firstCall(const Blocks& region) {
    for (auto* block : region) {
        for (auto& instruction : *block) {
            if (isRealCall(instruction)) return instruction.getDebugLoc();
        }
    }
    return {};
}

std::optional<Growth> growthAfter(const llvm::BranchInst& branch, bool condition, const llvm::DominatorTree& dominators) {
    auto* start = branch.getSuccessor(condition ? 0 : 1);
    auto* end = branch.getSuccessor(condition ? 1 : 0);
    if (start == end || !start->getSinglePredecessor() || !growsWhen(branch, condition)) return std::nullopt;
    auto region = regionFrom(start, dominators, end);
    if (region.empty() || !callsIn(region)) return std::nullopt;
    if (llvm::none_of(region, [](auto* block) { return storesReference(*block); })) {
        keepApart(region);
        return std::nullopt;
    }
    bool isWhole = llvm::all_of(region, [](auto* block) { return !block->isEHPad() && !llvm::isa<llvm::InvokeInst, llvm::ReturnInst>(block->getTerminator()); });
    return isWhole ? std::optional(Growth{region, firstCall(region)}) : std::nullopt;
}

bool returnsValues(const llvm::CodeExtractor& extractor) {
    llvm::SetVector<llvm::Value*> inputs;
    llvm::SetVector<llvm::Value*> outputs;
    llvm::SetVector<llvm::Value*> allocations;
    extractor.findInputsOutputs(inputs, outputs, allocations);
    return !outputs.empty();
}

void describe(llvm::Function& outlined, const llvm::Function& origin, llvm::DebugLoc position) {
    outlined.setName("grow:" + origin.getName());
    outlined.setSubprogram(nullptr);
    outlined.setGC(origin.getGC());
    outlined.removeFnAttr(llvm::Attribute::AlwaysInline);
    outlined.removeFnAttr(kSharedName);
    outlined.removeFnAttr(kBackwardName);
    outlined.addFnAttr(llvm::Attribute::Cold);
    outlined.addFnAttr(llvm::Attribute::NoInline);
    outlined.addFnAttr(llvm::Attribute::MinSize);
    outlined.addFnAttr(llvm::Attribute::OptimizeForSize);
    for (auto& block : outlined) {
        for (auto& instruction : block) instruction.setDebugLoc({});
    }
    llvm::cast<llvm::CallInst>(outlined.user_back())->setDebugLoc(position);
}

void outline(llvm::Function& function) {
    llvm::DominatorTree dominators(function);
    llvm::SmallVector<Growth, 2> growths;
    for (auto& block : function) {
        auto* branch = llvm::dyn_cast<llvm::BranchInst>(block.getTerminator());
        if (!branch || !branch->isConditional() || !dominators.isReachableFromEntry(&block)) continue;
        for (bool condition : {true, false}) {
            auto growth = growthAfter(*branch, condition, dominators);
            if (!growth) continue;
            bool isApart = llvm::none_of(growths, [&](auto& other) { return other.region.contains(growth->region.front()); });
            if (isApart) growths.push_back(std::move(*growth));
        }
    }
    if (growths.empty()) return;
    llvm::CodeExtractorAnalysisCache cache(function);
    for (auto& growth : growths) {
        llvm::CodeExtractor extractor(growth.region.getArrayRef(), &dominators);
        if (!extractor.isEligible() || takesNarrowReferences(extractor) || returnsValues(extractor)) continue;
        if (auto* outlined = extractor.extractCodeRegion(cache)) describe(*outlined, function, growth.position);
    }
}

}

void outlineGrowth(llvm::Module& module) {
    llvm::SmallVector<llvm::Function*, 64> functions;
    for (auto& function : module) {
        bool isCandidate = function.hasGC() && !function.isDeclaration() && !function.hasFnAttribute(llvm::Attribute::Cold);
        if (isCandidate && function.getInstructionCount() <= kLargestFunction) functions.push_back(&function);
    }
    for (auto* function : functions) outline(*function);
}

}
