#include "IndexRanges.h"

#include "llvm/Analysis/LoopInfo.h"
#include "llvm/Analysis/ScalarEvolution.h"
#include "llvm/Analysis/ScalarEvolutionExpressions.h"
#include "llvm/IR/Instructions.h"
#include "llvm/IR/PatternMatch.h"

namespace sora {

namespace {

using namespace llvm::PatternMatch;

llvm::Value* maskedValue(llvm::Instruction& instruction) {
    llvm::Value* wide;
    return instruction.getType()->isIntegerTy(64) && match(&instruction, m_And(m_Value(wide), m_SpecificInt(UINT32_MAX))) ? wide : nullptr;
}

bool startsPositive(const llvm::SCEV* index, llvm::ScalarEvolution& evolution) {
    auto* recurrence = llvm::dyn_cast<llvm::SCEVAddRecExpr>(index);
    if (!recurrence || !recurrence->isAffine() || !recurrence->hasNoSignedWrap()) return false;
    auto* largest = evolution.getConstant(llvm::APInt::getSignedMaxValue(64));
    return evolution.isKnownNonNegative(recurrence->getStepRecurrence(evolution)) &&
           evolution.isLoopEntryGuardedByCond(recurrence->getLoop(), llvm::CmpInst::ICMP_ULE, recurrence->getStart(), largest);
}

bool fitsWord(llvm::Value& value, const llvm::Instruction& position, llvm::ScalarEvolution& evolution) {
    auto* index = evolution.getSCEV(&value);
    auto* largest = evolution.getConstant(llvm::APInt::getMaxValue(32).zext(64));
    evolution.getSignExtendExpr(index, llvm::Type::getInt128Ty(value.getContext()));
    if (!evolution.isKnownPredicateAt(llvm::CmpInst::ICMP_SLE, index, largest, &position)) return false;
    return evolution.isKnownNonNegative(index) || startsPositive(index, evolution);
}

}

llvm::PreservedAnalyses IndexRangesPass::run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses) {
    auto& evolution = analyses.getResult<llvm::ScalarEvolutionAnalysis>(function);
    llvm::SmallVector<llvm::Instruction*, 8> masks;
    for (auto* loop : analyses.getResult<llvm::LoopAnalysis>(function).getLoopsInPreorder()) {
        if (!loop->isInnermost()) continue;
        for (auto* block : loop->blocks()) {
            for (auto& instruction : *block) {
                auto* wide = maskedValue(instruction);
                if (wide && fitsWord(*wide, instruction, evolution)) masks.push_back(&instruction);
            }
        }
    }
    for (auto* mask : masks) {
        mask->replaceAllUsesWith(maskedValue(*mask));
        mask->eraseFromParent();
    }
    return masks.empty() ? llvm::PreservedAnalyses::all() : llvm::PreservedAnalyses::none();
}

}
