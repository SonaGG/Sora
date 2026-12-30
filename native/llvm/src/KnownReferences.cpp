#include "KnownReferences.h"

#include "Format.h"
#include "llvm/IR/Dominators.h"
#include "llvm/IR/InstIterator.h"
#include "llvm/IR/Instructions.h"
#include "llvm/IR/PatternMatch.h"
#include "llvm/Transforms/Utils/Local.h"

namespace sora {

namespace {

llvm::Value* knownReference(llvm::SelectInst& select) {
    using namespace llvm::PatternMatch;
    auto* type = llvm::dyn_cast<llvm::PointerType>(select.getType());
    if (!type || type->getAddressSpace() != kManagedAddressSpace || !llvm::isa<llvm::ConstantPointerNull>(select.getTrueValue())) return nullptr;
    llvm::CmpPredicate predicate;
    if (!match(select.getCondition(), m_ICmp(predicate, m_Value(), m_Zero())) || predicate != llvm::CmpInst::ICMP_EQ) return nullptr;
    return match(select.getFalseValue(), m_IntToPtr(m_Or(m_Value(), m_ConstantInt()))) ? select.getFalseValue() : nullptr;
}

bool needsObject(const llvm::Use& use) {
    auto* user = use.getUser();
    if (auto* load = llvm::dyn_cast<llvm::LoadInst>(user)) return use.getOperandNo() == load->getPointerOperandIndex();
    if (auto* store = llvm::dyn_cast<llvm::StoreInst>(user)) return use.getOperandNo() == store->getPointerOperandIndex();
    auto* offset = llvm::dyn_cast<llvm::GetElementPtrInst>(user);
    return offset && offset->isInBounds() && use.getOperandNo() == 0;
}

void useBehindChecks(llvm::SelectInst& select, llvm::Value& reference, llvm::DominatorTree& tree) {
    using namespace llvm::PatternMatch;
    for (auto* user : llvm::SmallVector<llvm::User*>(select.users())) {
        llvm::CmpPredicate predicate;
        if (!match(user, m_ICmp(predicate, m_Specific(&select), m_Zero())) || !llvm::ICmpInst::isEquality(predicate)) continue;
        for (auto* consumer : user->users()) {
            auto* branch = llvm::dyn_cast<llvm::BranchInst>(consumer);
            if (!branch || !branch->isConditional() || branch->getSuccessor(0) == branch->getSuccessor(1)) continue;
            llvm::BasicBlockEdge edge(branch->getParent(), branch->getSuccessor(predicate == llvm::CmpInst::ICMP_EQ ? 1 : 0));
            llvm::replaceDominatedUsesWith(&select, &reference, tree, edge);
        }
    }
}

}

llvm::PreservedAnalyses KnownReferencesPass::run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses) {
    auto& tree = analyses.getResult<llvm::DominatorTreeAnalysis>(function);
    for (auto& instruction : llvm::instructions(function)) {
        auto* select = llvm::dyn_cast<llvm::SelectInst>(&instruction);
        auto* reference = select ? knownReference(*select) : nullptr;
        if (!reference) continue;
        select->replaceUsesWithIf(reference, needsObject);
        useBehindChecks(*select, *reference, tree);
    }
    llvm::PreservedAnalyses preserved;
    preserved.preserveSet<llvm::CFGAnalyses>();
    return preserved;
}

}
