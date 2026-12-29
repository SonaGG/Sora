#include "RangeCheck.h"

#include "llvm/IR/Constants.h"

namespace sora {

namespace {

bool isCount(const llvm::Type& type) { return type.isIntegerTy(32) || type.isIntegerTy(64); }

bool fails(const llvm::BasicBlock& block) {
    auto* call = llvm::dyn_cast<llvm::InvokeInst>(block.getTerminator());
    return llvm::isa<llvm::UnreachableInst>(call ? call->getNormalDest()->getTerminator() : block.getTerminator());
}

void separate(RangeCheck& check, llvm::Value* index) {
    check.base = index;
    if (auto* constant = llvm::dyn_cast<llvm::ConstantInt>(index)) {
        check.base = nullptr;
        check.offset = constant->getSExtValue();
        auto* extension = llvm::dyn_cast<llvm::ZExtInst>(check.length);
        if (extension && extension->getSrcTy()->isIntegerTy(32) && llvm::isUInt<31>(check.offset)) check.length = extension->getOperand(0);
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
    if (!compare || !isCount(*compare->getOperand(0)->getType())) return std::nullopt;
    auto* index = compare->getOperand(0);
    auto* length = compare->getOperand(1);
    auto predicate = compare->getPredicate();
    if (predicate == llvm::CmpInst::ICMP_UGT || predicate == llvm::CmpInst::ICMP_ULE) {
        std::swap(index, length);
        predicate = llvm::CmpInst::getSwappedPredicate(predicate);
    }
    auto* limit = llvm::dyn_cast<llvm::ConstantInt>(length);
    bool followsPrevious = compare->isEquality() && limit && !limit->isZero();
    if (compare->isEquality() && limit) {
        std::swap(index, length);
        predicate = predicate == llvm::CmpInst::ICMP_NE ? llvm::CmpInst::ICMP_ULT : llvm::CmpInst::ICMP_UGE;
    }
    bool isInsideFirst = predicate == llvm::CmpInst::ICMP_ULT;
    if (!isInsideFirst && predicate != llvm::CmpInst::ICMP_UGE) return std::nullopt;
    RangeCheck check{branch, index, nullptr, length, 0, branch->getSuccessor(isInsideFirst ? 0 : 1),
                     branch->getSuccessor(isInsideFirst ? 1 : 0), followsPrevious};
    if (check.inside == check.outside || !fails(*check.outside) || fails(*check.inside)) return std::nullopt;
    separate(check, index);
    return check;
}

}
