#include "WideLoops.h"

#include "LoopCopy.h"
#include "llvm/Analysis/ScalarEvolution.h"
#include "llvm/Analysis/TargetTransformInfo.h"
#include "llvm/IR/IRBuilder.h"
#include "llvm/IR/InstIterator.h"
#include "llvm/IR/Module.h"
#include "llvm/Transforms/Scalar/LoopPassManager.h"
#include "llvm/Transforms/Scalar/LoopRotation.h"
#include "llvm/Transforms/Utils/LCSSA.h"
#include "llvm/Transforms/Utils/LoopSimplify.h"
#include "llvm/Transforms/Utils/LoopUtils.h"
#include "llvm/Transforms/Utils/ScalarEvolutionExpander.h"
#include "llvm/Transforms/Vectorize/LoopVectorize.h"

namespace sora {

namespace {

constexpr char kLevelName[] = "sora_vector_level";
constexpr uint64_t kFewestTrips = 96;
constexpr unsigned kTripCountBudget = 4;

struct Version {
    unsigned level;
    const char* suffix;
    const char* processor;
    const char* features;
    const char* preferredWidth;
    unsigned narrowerBits;
};

constexpr Version kVersions[] = {
    {2, ":avx2", "x86-64-v3", "-fma", "256", 128},
    {3, ":avx512", "x86-64-v4", "", "512", 256},
};

struct WideLoop {
    LoopCopy copy;
    llvm::SmallVector<std::pair<unsigned, llvm::Function*>, 2> versions;
    llvm::Value* isLong = nullptr;
};

bool usesWidth(llvm::Function& function, unsigned narrowerBits) {
    return llvm::any_of(llvm::instructions(function), [&](llvm::Instruction& instruction) {
        if (!llvm::isa<llvm::LoadInst, llvm::StoreInst>(instruction)) return false;
        auto* type = llvm::getLoadStoreType(&instruction);
        return type->isVectorTy() && type->getPrimitiveSizeInBits().getFixedValue() > narrowerBits;
    });
}

class WideLoops {
public:
    WideLoops(llvm::Function& function, llvm::FunctionAnalysisManager& analyses, unsigned largestLevel)
        : function_(function), analyses_(analyses), largestLevel_(largestLevel) {}

    bool run() {
        if (analyses_.getResult<llvm::LoopAnalysis>(function_).empty()) return false;
        llvm::FunctionPassManager canonicalization;
        canonicalization.addPass(llvm::createFunctionToLoopPassAdaptor(llvm::LoopRotatePass()));
        analyses_.invalidate(function_, canonicalization.run(function_, analyses_));
        for (auto* loop : analyses_.getResult<llvm::LoopAnalysis>(function_).getLoopsInPreorder()) widen(*loop);
        for (auto& loop : loops_) measure(loop);
        for (auto& loop : loops_) dispatch(loop);
        return true;
    }

private:
    void widen(llvm::Loop& loop) {
        if (!loop.isInnermost() || llvm::hasVectorizeTransformation(&loop) == llvm::TM_Disable) return;
        auto& evolution = analyses_.getResult<llvm::ScalarEvolutionAnalysis>(function_);
        auto mostTrips = evolution.getSmallConstantMaxTripCount(&loop);
        if (!evolution.hasLoopInvariantBackedgeTakenCount(&loop) || (mostTrips && mostTrips < kFewestTrips)) return;
        auto copy = LoopCopy::of(loop);
        if (!copy) return;
        WideLoop wide{std::move(*copy), {}};
        for (auto& version : kVersions) {
            if (version.level > largestLevel_) break;
            auto* function = vectorize(wide.copy, version);
            if (!function) break;
            wide.versions.push_back({version.level, function});
        }
        if (!wide.versions.empty()) loops_.push_back(std::move(wide));
    }

    llvm::Function* vectorize(const LoopCopy& copy, const Version& version) {
        auto* function = copy.build(function_.getName() + version.suffix);
        function->addFnAttr("target-cpu", version.processor);
        function->addFnAttr("target-features", version.features);
        function->addFnAttr("prefer-vector-width", version.preferredWidth);
        llvm::FunctionPassManager vectorization;
        vectorization.addPass(llvm::LoopSimplifyPass());
        vectorization.addPass(llvm::LCSSAPass());
        vectorization.addPass(llvm::LoopVectorizePass());
        analyses_.invalidate(*function, vectorization.run(*function, analyses_));
        if (usesWidth(*function, version.narrowerBits)) return function;
        analyses_.clear(*function, function->getName());
        function->eraseFromParent();
        return nullptr;
    }

    void measure(WideLoop& wide) {
        auto& loop = wide.copy.loop();
        auto& evolution = analyses_.getResult<llvm::ScalarEvolutionAnalysis>(function_);
        auto& costs = analyses_.getResult<llvm::TargetIRAnalysis>(function_);
        auto* count = evolution.getExitCount(&loop, loop.getLoopLatch());
        auto* position = loop.getLoopPreheader()->getTerminator();
        llvm::SCEVExpander expander(evolution, function_.getDataLayout(), "");
        if (llvm::isa<llvm::SCEVConstant, llvm::SCEVCouldNotCompute>(count)) return;
        if (!expander.isSafeToExpandAt(count, position) || expander.isHighCostExpansion(count, &loop, kTripCountBudget, &costs, position)) return;
        auto* trips = expander.expandCodeFor(count, count->getType(), position);
        wide.isLong = llvm::IRBuilder<>(position).CreateICmpUGE(trips, llvm::ConstantInt::get(trips->getType(), kFewestTrips - 1));
    }

    void dispatch(const WideLoop& wide) {
        auto* preheader = wide.copy.loop().getLoopPreheader();
        auto* narrow = preheader->splitBasicBlock(preheader->getTerminator()->getIterator());
        preheader->getTerminator()->eraseFromParent();
        llvm::IRBuilder<> builder(preheader);
        auto* type = builder.getInt32Ty();
        auto* variable = llvm::cast<llvm::GlobalVariable>(function_.getParent()->getOrInsertGlobal(kLevelName, type));
        variable->setDSOLocal(true);
        auto* level = builder.CreateLoad(type, variable);
        auto supports = [&](llvm::IRBuilder<>& position, unsigned required) { return position.CreateICmpUGE(level, position.getInt32(required)); };
        llvm::BasicBlock* target = nullptr;
        for (auto [required, version] : wide.versions) {
            auto* call = wide.copy.call(*version);
            if (!target) {
                target = call;
                continue;
            }
            llvm::IRBuilder<> choice(llvm::BasicBlock::Create(function_.getContext(), "", &function_, target));
            choice.CreateCondBr(supports(choice, required), call, target);
            target = choice.GetInsertBlock();
        }
        auto* isSupported = supports(builder, wide.versions.front().first);
        builder.CreateCondBr(wide.isLong ? builder.CreateLogicalAnd(wide.isLong, isSupported) : isSupported, target, narrow);
    }

    llvm::Function& function_;
    llvm::FunctionAnalysisManager& analyses_;
    unsigned largestLevel_;
    std::vector<WideLoop> loops_;
};

}

llvm::PreservedAnalyses WideLoopsPass::run(llvm::Module& module, llvm::ModuleAnalysisManager& analyses) {
    auto& triple = module.getTargetTriple();
    bool isSupported = triple.getArch() == llvm::Triple::x86_64 && (triple.isOSWindows() || triple.isOSLinux());
    if (!isSupported || largestLevel_ < std::begin(kVersions)->level) return llvm::PreservedAnalyses::all();
    auto& functions = analyses.getResult<llvm::FunctionAnalysisManagerModuleProxy>(module).getManager();
    std::vector<llvm::Function*> managed;
    for (auto& function : module) {
        if (function.hasGC() && !function.isDeclaration()) managed.push_back(&function);
    }
    for (auto* function : managed) {
        if (WideLoops(*function, functions, largestLevel_).run()) functions.invalidate(*function, llvm::PreservedAnalyses::none());
    }
    return llvm::PreservedAnalyses::none();
}

}
