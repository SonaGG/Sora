#include "RangeCheck.h"

#include "llvm/IR/Constants.h"

namespace sora {

namespace {

bool fails(const llvm::BasicBlock& block) { return llvm::isa<llvm::UnreachableInst>(block.getTerminator()); }

void separate(RangeCheck& check, llvm::Value* index) {
    check.base = index;
    if (auto* constant = llvm::dyn_cast<llvm::ConstantInt>(index)) {
        check.base = nullptr;
        check.offset = constant->getSExtValue();
        return;
    }
    auto* sum = llvm::dyn_cast<llvm::BinaryOperator>(index);
    if (!sum) return;
    auto* constant = llvm::dyn_cast<llvm::ConstantInt>(sum->getOperand(1));
    auto* disjoint = llvm::dyn_cast<llvm::PossiblyDisjointInst>(sum);
    if (!constant || !(sum->getOpcode() == llvm::Instruction::Add || (disjoint && disjoint->isDisjoint()))) return;
    check.base = sum->getOperand(0);
    check.offset = constant->getSExtValue();
}

}

std::optional<RangeCheck> RangeCheck::of(llvm::BasicBlock& block) {
    auto* branch = llvm::dyn_cast<llvm::BranchInst>(block.getTerminator());
    if (!branch || !branch->isConditional()) return std::nullopt;
    auto* compare = llvm::dyn_cast<llvm::ICmpInst>(branch->getCondition());
    if (!compare || !compare->getOperand(0)->getType()->isIntegerTy(32)) return std::nullopt;
    auto* index = compare->getOperand(0);
    auto* length = compare->getOperand(1);
    auto predicate = compare->getPredicate();
    if (predicate == llvm::CmpInst::ICMP_UGT || predicate == llvm::CmpInst::ICMP_ULE) {
        std::swap(index, length);
        predicate = llvm::CmpInst::getSwappedPredicate(predicate);
    }
    bool isInsideFirst = predicate == llvm::CmpInst::ICMP_ULT;
    if (!isInsideFirst && predicate != llvm::CmpInst::ICMP_UGE) return std::nullopt;
    RangeCheck check{branch, index, nullptr, length, 0, branch->getSuccessor(isInsideFirst ? 0 : 1), branch->getSuccessor(isInsideFirst ? 1 : 0)};
    if (check.inside == check.outside || !fails(*check.outside) || fails(*check.inside)) return std::nullopt;
    separate(check, index);
    return check;
}

}
