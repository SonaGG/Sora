#include "SteppedLoops.h"

#include "llvm/Analysis/LoopInfo.h"
#include "llvm/Analysis/ScalarEvolutionExpressions.h"
#include "llvm/Transforms/Utils/LoopUtils.h"

namespace sora {

namespace {

constexpr char kVectorization[] = "llvm.loop.vectorize.enable";

bool needsDivision(const llvm::SCEV* count) {
    return !llvm::isa<llvm::SCEVCouldNotCompute>(count) && llvm::SCEVExprContains(count, [](const llvm::SCEV* part) {
        auto* division = llvm::dyn_cast<llvm::SCEVUDivExpr>(part);
        return division && !llvm::isa<llvm::SCEVConstant>(division->getRHS());
    });
}

}

llvm::PreservedAnalyses SteppedLoopsPass::run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses) {
    auto& evolution = analyses.getResult<llvm::ScalarEvolutionAnalysis>(function);
    for (auto* loop : analyses.getResult<llvm::LoopAnalysis>(function).getLoopsInPreorder()) {
        if (loop->isInnermost() && needsDivision(evolution.getBackedgeTakenCount(loop))) llvm::addStringMetadataToLoop(loop, kVectorization);
    }
    return llvm::PreservedAnalyses::all();
}

}
