#include "Pipeline.h"

#include "Allocations.h"
#include "ChangeProbing.h"
#include "CheckGrouping.h"
#include "Conversions.h"
#include "FailureOutlining.h"
#include "FieldHoisting.h"
#include "Format.h"
#include "FrameTables.h"
#include "GlobalChecks.h"
#include "GrowthOutlining.h"
#include "Holds.h"
#include "ImageAddresses.h"
#include "IndexRanges.h"
#include "InitializationChecks.h"
#include "InlineBudget.h"
#include "InlineCredits.h"
#include "JumpSplitting.h"
#include "KnownReferences.h"
#include "LengthHoisting.h"
#include "ObjectiveReferences.h"
#include "PollPlacement.h"
#include "RangeSplitting.h"
#include "RecursionInlining.h"
#include "ReferenceAnchors.h"
#include "RuntimeIntrinsics.h"
#include "SafepointVerifier.h"
#include "ScanSeparation.h"
#include "SteppedLoops.h"
#include "WideLoops.h"
#include "llvm/IR/InstIterator.h"
#include "llvm/IR/PassInstrumentation.h"
#include "llvm/IR/Verifier.h"
#include "llvm/Passes/PassBuilder.h"
#include "llvm/Support/raw_ostream.h"
#include "llvm/Transforms/AggressiveInstCombine/AggressiveInstCombine.h"
#include "llvm/Transforms/IPO/AlwaysInliner.h"
#include "llvm/Transforms/InstCombine/InstCombine.h"
#include "llvm/Transforms/Scalar/EarlyCSE.h"
#include "llvm/Transforms/Scalar/RewriteStatepointsForGC.h"
#include "llvm/Transforms/Scalar/SimplifyCFG.h"
#include "llvm/Transforms/Utils/LCSSA.h"
#include "llvm/Transforms/Utils/LoopSimplify.h"

namespace sora {

namespace {

constexpr int kInlineLimit = 350;
constexpr llvm::StringLiteral kRelativeTables = "RelLookupTableConverterPass";

llvm::OptimizationLevel levelOf(unsigned level) {
    switch (level) {
        case 0: return llvm::OptimizationLevel::O0;
        case 1: return llvm::OptimizationLevel::O1;
        case 3: return llvm::OptimizationLevel::O3;
        case 4: return llvm::OptimizationLevel::Os;
        default: return llvm::OptimizationLevel::O2;
    }
}

void groupChecks(llvm::FunctionPassManager& passes, bool isLast) {
    passes.addPass(CheckGroupingPass(isLast));
    passes.addPass(llvm::SimplifyCFGPass());
    passes.addPass(llvm::AggressiveInstCombinePass());
}

void addRangeChecks(llvm::FunctionPassManager& passes, llvm::OptimizationLevel level) {
    bool isFast = !level.isOptimizingForSize() && level.getSpeedupLevel() >= 2;
    passes.addPass(InitializationChecksPass(isFast));
    passes.addPass(LengthHoistingPass());
    if (!isFast) return;
    passes.addPass(llvm::LoopSimplifyPass());
    passes.addPass(FieldHoistingPass());
    passes.addPass(JumpSplittingPass());
    passes.addPass(llvm::LoopSimplifyPass());
    passes.addPass(llvm::LCSSAPass());
    passes.addPass(ChangeProbingPass());
    passes.addPass(llvm::LoopSimplifyPass());
    passes.addPass(llvm::LCSSAPass());
    passes.addPass(IndexRangesPass());
    passes.addPass(RangeSplittingPass());
    groupChecks(passes, false);
    passes.addPass(llvm::InstCombinePass());
    passes.addPass(llvm::SimplifyCFGPass());
    passes.addPass(llvm::LoopSimplifyPass());
    passes.addPass(llvm::LCSSAPass());
    passes.addPass(ScanSeparationPass());
    passes.addPass(llvm::LoopSimplifyPass());
    passes.addPass(SteppedLoopsPass());
}

void unrollRecursion(llvm::ModulePassManager& passes, llvm::OptimizationLevel level, llvm::ThinOrFullLTOPhase) {
    if (level.isOptimizingForSize() || level.getSpeedupLevel() < 2) return;
    passes.addPass(RecursionInliningPass());
    llvm::FunctionPassManager cleanup;
    cleanup.addPass(llvm::EarlyCSEPass(true));
    cleanup.addPass(llvm::InstCombinePass());
    cleanup.addPass(llvm::SimplifyCFGPass());
    passes.addPass(llvm::createModuleToFunctionPassAdaptor(std::move(cleanup)));
}

void forgetReturnedArguments(llvm::Module& module) {
    for (auto& function : module) {
        for (auto& instruction : llvm::instructions(function)) {
            auto* call = llvm::dyn_cast<llvm::CallBase>(&instruction);
            if (!call) continue;
            for (unsigned index = 0; index < call->arg_size(); ++index) call->removeParamAttr(index, llvm::Attribute::Returned);
        }
    }
}

void separateSafepoints(llvm::Module& module) {
    unsigned next = 0;
    for (auto& function : module) {
        for (auto& instruction : llvm::instructions(function)) {
            auto* call = llvm::dyn_cast<llvm::CallBase>(&instruction);
            if (call && call->hasFnAttr(llvm::Attribute::NoMerge)) call->addFnAttr(llvm::Attribute::get(module.getContext(), "statepoint-id", std::to_string(++next)));
        }
    }
}

void replaceObjects(llvm::FunctionPassManager& passes, llvm::OptimizationLevel) { passes.addPass(ScalarReplacementPass()); }

struct ContextInliningPass : llvm::PassInfoMixin<ContextInliningPass> {
    llvm::PreservedAnalyses run(llvm::Module& module, llvm::ModuleAnalysisManager&) {
        for (auto& function : module) {
            if (!function.hasFnAttribute(kContextName) || function.isDeclaration()) continue;
            function.removeFnAttr(llvm::Attribute::OptimizeNone);
            function.removeFnAttr(llvm::Attribute::NoInline);
            function.addFnAttr(llvm::Attribute::AlwaysInline);
        }
        return llvm::PreservedAnalyses::none();
    }
};

void placeAllocations(llvm::ModulePassManager& passes, llvm::OptimizationLevel level, bool collects) {
    if (level == llvm::OptimizationLevel::O0) return;
    passes.addPass(llvm::createModuleToFunctionPassAdaptor(ScalarReplacementPass()));
    passes.addPass(ContextInliningPass());
    passes.addPass(llvm::AlwaysInlinerPass());
    passes.addPass(AllocationExpansionPass(collects));
}

std::string verify(llvm::Module& module) {
    std::string message;
    llvm::raw_string_ostream stream(message);
    llvm::verifyModule(module, &stream);
    return message;
}

}

std::string optimize(llvm::Module& module, llvm::TargetMachine& machine, unsigned level, unsigned compressedShift, unsigned vectorLevel, bool collects) {
    if (auto message = verify(module); !message.empty()) return message;
    expandRuntimeCalls(module);
    expandHolds(module);
    expandObjectiveReferences(module);
    if (level == 0) {
        expandAllocations(module);
    } else {
        describeAllocations(module);
        outlineFailures(module);
        if (level == 2 || level == 3) outlineGrowth(module);
        creditCheapCalls(module);
        limitAbsorption(module);
    }
    llvm::LoopAnalysisManager loops;
    llvm::FunctionAnalysisManager functions;
    llvm::CGSCCAnalysisManager components;
    llvm::ModuleAnalysisManager modules;
    llvm::PipelineTuningOptions tuning;
    tuning.MergeFunctions = level != 0;
    if (level == 2 || level == 3) tuning.InlinerThreshold = kInlineLimit;
    tuning.SLPVectorization = level != 0;
    llvm::PassInstrumentationCallbacks callbacks;
    callbacks.registerShouldRunOptionalPassCallback([](llvm::StringRef pass, llvm::Any) { return pass != kRelativeTables; });
    llvm::PassBuilder builder(&machine, tuning, std::nullopt, &callbacks);
    builder.registerModuleAnalyses(modules);
    builder.registerCGSCCAnalyses(components);
    builder.registerFunctionAnalyses(functions);
    builder.registerLoopAnalyses(loops);
    builder.crossRegisterProxies(loops, functions, components, modules);

    builder.registerScalarOptimizerLateEPCallback(replaceObjects);
    builder.registerVectorizerEndEPCallback([](llvm::FunctionPassManager& passes, llvm::OptimizationLevel speed) {
        if (speed == llvm::OptimizationLevel::O2 || speed == llvm::OptimizationLevel::O3) groupChecks(passes, true);
    });
    builder.registerOptimizerEarlyEPCallback([collects](auto& passes, auto level, auto) { placeAllocations(passes, level, collects); });
    builder.registerOptimizerEarlyEPCallback(unrollRecursion);
    builder.registerOptimizerEarlyEPCallback([vectorLevel](llvm::ModulePassManager& passes, llvm::OptimizationLevel speed, llvm::ThinOrFullLTOPhase) {
        llvm::FunctionPassManager checks;
        addRangeChecks(checks, speed);
        passes.addPass(llvm::createModuleToFunctionPassAdaptor(std::move(checks)));
        if (speed == llvm::OptimizationLevel::O2 || speed == llvm::OptimizationLevel::O3) passes.addPass(WideLoopsPass(vectorLevel));
    });
    auto passes = level == 0 ? builder.buildO0DefaultPipeline(llvm::OptimizationLevel::O0)
                             : builder.buildPerModuleDefaultPipeline(levelOf(level));
    if (collects) {
        if (level != 0) passes.addPass(llvm::createModuleToFunctionPassAdaptor(llvm::LoopSimplifyPass()));
        passes.addPass(PollPlacementPass());
    }
    passes.run(module, modules);
    if (level != 0) {
        outlineFailures(module);
        modules.invalidate(module, llvm::PreservedAnalyses::none());
    }
    llvm::ModulePassManager placement;
    placement.addPass(llvm::createModuleToFunctionPassAdaptor(ConversionPlacementPass()));
    placement.run(module, modules);
    if (auto message = collects ? verifySafepoints(module) : std::string(); !message.empty()) return message;

    llvm::ModulePassManager lowering;
    if (collects) {
        forgetReturnedArguments(module);
        separateSafepoints(module);
        lowering.addPass(llvm::RewriteStatepointsForGC());
    }
    lowering.addPass(ConversionLoweringPass(compressedShift));
    if (level != 0) {
        llvm::FunctionPassManager cleanup;
        if (referenceBase(module)) cleanup.addPass(KnownReferencesPass());
        cleanup.addPass(llvm::EarlyCSEPass(true));
        cleanup.addPass(llvm::InstCombinePass());
        if (referenceBase(module)) cleanup.addPass(ReferenceAnchorsPass());
        lowering.addPass(llvm::createModuleToFunctionPassAdaptor(std::move(cleanup)));
    }
    lowering.run(module, modules);
    foldGlobalChecks(module);
    requireFrameTables(module);
    return verify(module);
}

}
