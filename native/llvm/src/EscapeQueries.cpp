#include "EscapeQueries.h"

#include "Allocations.h"
#include "Format.h"
#include "llvm/IR/Constants.h"
#include "llvm/IR/InstIterator.h"
#include "llvm/IR/IRBuilder.h"
#include "llvm/IR/Instructions.h"
#include "llvm/Transforms/Utils/BasicBlockUtils.h"

namespace sora {

namespace {

bool isAlternative(const llvm::Value& first, const llvm::Value& second) {
    bool isFirst = isCallTo(first, kNewName) && llvm::isa<llvm::ConstantPointerNull>(second);
    return isFirst || isCallTo(second, kNewName) && llvm::isa<llvm::ConstantPointerNull>(first);
}

void confirm(llvm::CallInst& query) {
    query.replaceAllUsesWith(llvm::ConstantInt::getTrue(query.getContext()));
    query.eraseFromParent();
}

}

bool isGuarded(const llvm::Use& use, llvm::ArrayRef<llvm::CallInst*> queries, const llvm::DominatorTree& dominators) {
    for (auto* query : queries) {
        for (auto* user : query->users()) {
            auto* branch = llvm::dyn_cast<llvm::BranchInst>(user);
            if (!branch || branch->getSuccessor(0) == branch->getSuccessor(1)) continue;
            if (dominators.dominates(llvm::BasicBlockEdge(branch->getParent(), branch->getSuccessor(0)), use)) return true;
        }
    }
    return false;
}

bool separateChoices(llvm::Function& function) {
    llvm::SmallVector<llvm::SelectInst*, 4> choices;
    for (auto& instruction : llvm::instructions(function)) {
        auto* choice = llvm::dyn_cast<llvm::SelectInst>(&instruction);
        if (choice && isAlternative(*choice->getTrueValue(), *choice->getFalseValue())) choices.push_back(choice);
    }
    for (auto* choice : choices) {
        llvm::Instruction* whenTrue = nullptr;
        llvm::Instruction* whenFalse = nullptr;
        llvm::SplitBlockAndInsertIfThenElse(choice->getCondition(), choice, &whenTrue, &whenFalse);
        llvm::IRBuilder<> builder(choice);
        auto* joined = builder.CreatePHI(choice->getType(), 2);
        joined->addIncoming(choice->getTrueValue(), whenTrue->getParent());
        joined->addIncoming(choice->getFalseValue(), whenFalse->getParent());
        choice->replaceAllUsesWith(joined);
        choice->eraseFromParent();
    }
    return !choices.empty();
}

bool confirmEscapes(llvm::Function& function) {
    bool isChanged = false;
    for (auto& instruction : llvm::make_early_inc_range(llvm::instructions(function))) {
        if (!isCallTo(instruction, kEscapedName)) continue;
        confirm(llvm::cast<llvm::CallInst>(instruction));
        isChanged = true;
    }
    return isChanged;
}

void confirmEscapes(llvm::Module& module) {
    auto* query = module.getFunction(kEscapedName);
    if (!query) return;
    for (auto* user : llvm::make_early_inc_range(query->users())) confirm(*llvm::cast<llvm::CallInst>(user));
    query->eraseFromParent();
}

}
