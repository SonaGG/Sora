#include "ReferenceAnchors.h"

#include "ImageAddresses.h"
#include "llvm/IR/InstIterator.h"
#include "llvm/IR/Instructions.h"
#include "llvm/IR/Module.h"
#include "llvm/IR/PatternMatch.h"

namespace sora {

llvm::PreservedAnalyses ReferenceAnchorsPass::run(llvm::Function& function, llvm::FunctionAnalysisManager&) {
    using namespace llvm::PatternMatch;
    auto base = referenceBase(*function.getParent());
    llvm::SmallVector<llvm::Instruction*> addresses;
    for (auto& instruction : llvm::instructions(function)) {
        if (instruction.getType()->isIntegerTy(64) && match(&instruction, m_Or(m_Value(), m_SpecificInt(base)))) addresses.push_back(&instruction);
    }
    if (addresses.empty()) return llvm::PreservedAnalyses::all();
    auto* type = llvm::Type::getInt64Ty(function.getContext());
    auto* anchor = llvm::CastInst::Create(llvm::Instruction::BitCast, llvm::ConstantInt::get(type, base), type, "", function.getEntryBlock().getFirstInsertionPt());
    for (auto* address : addresses) {
        auto* sum = llvm::BinaryOperator::CreateNUWAdd(anchor, address->getOperand(0), "", address->getIterator());
        address->replaceAllUsesWith(sum);
        address->eraseFromParent();
    }
    llvm::PreservedAnalyses preserved;
    preserved.preserveSet<llvm::CFGAnalyses>();
    return preserved;
}

}
