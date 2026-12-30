#include "TupleSplitting.h"

#include "ReferenceWidening.h"
#include "SafepointVerifier.h"
#include "llvm/IR/Constants.h"
#include "llvm/IR/InstIterator.h"
#include "llvm/Transforms/Utils/BasicBlockUtils.h"

namespace sora {

namespace {

bool forwards(const llvm::Instruction& tuple) {
    return llvm::isa<llvm::PHINode, llvm::SelectInst, llvm::FreezeInst, llvm::InsertValueInst>(tuple);
}

void separateResults(llvm::ArrayRef<llvm::Instruction*> tuples) {
    for (auto* tuple : tuples) {
        auto* invoke = llvm::dyn_cast<llvm::InvokeInst>(tuple);
        if (invoke && !invoke->getNormalDest()->getSinglePredecessor()) llvm::SplitEdge(invoke->getParent(), invoke->getNormalDest());
    }
}

}

bool TupleSplitting::run() {
    llvm::SmallVector<llvm::Instruction*, 8> tuples;
    for (auto& instruction : llvm::instructions(function_)) {
        if (isNarrowTuple(&instruction)) tuples.push_back(&instruction);
    }
    if (llvm::none_of(tuples, survivesSafepoint)) return false;
    separateResults(tuples);
    for (auto* tuple : tuples) replace(*tuple);
    llvm::erase_if(tuples, [](llvm::Instruction* tuple) { return !forwards(*tuple); });
    for (auto* tuple : tuples) tuple->replaceAllUsesWith(llvm::PoisonValue::get(tuple->getType()));
    for (auto* tuple : tuples) tuple->eraseFromParent();
    return true;
}

void TupleSplitting::replace(llvm::Instruction& tuple) {
    llvm::SmallVector<llvm::Use*, 4> uses;
    for (auto& use : tuple.uses()) uses.push_back(&use);
    for (auto* use : uses) {
        auto* user = llvm::cast<llvm::Instruction>(use->getUser());
        if (auto* extracted = llvm::dyn_cast<llvm::ExtractValueInst>(user)) {
            auto* value = part(&tuple, extracted->getIndices().front());
            if (value == extracted) continue;
            extracted->replaceAllUsesWith(value);
            extracted->eraseFromParent();
        } else if (!isNarrowTuple(user) || !forwards(*user)) {
            rebuild(*use);
        }
    }
}

void TupleSplitting::rebuild(llvm::Use& use) {
    auto* consumer = llvm::cast<llvm::Instruction>(use.getUser());
    auto* tuple = use.get();
    llvm::Value* copy = llvm::PoisonValue::get(tuple->getType());
    for (unsigned index = 0; index < tuple->getType()->getStructNumElements(); ++index) {
        copy = llvm::InsertValueInst::Create(copy, part(tuple, index), index, "", consumer->getIterator());
    }
    use.set(copy);
}

llvm::Value* TupleSplitting::part(llvm::Value* tuple, unsigned index) {
    if (auto* constant = llvm::dyn_cast<llvm::Constant>(tuple)) return constant->getAggregateElement(index);
    if (llvm::Value* known = parts_.lookup({tuple, index})) return known;
    auto* type = tuple->getType()->getStructElementType(index);
    if (auto* phi = llvm::dyn_cast<llvm::PHINode>(tuple)) {
        auto* merged = llvm::PHINode::Create(type, phi->getNumIncomingValues(), "", phi->getIterator());
        parts_[{tuple, index}] = merged;
        for (unsigned incoming = 0; incoming < phi->getNumIncomingValues(); ++incoming) {
            auto* value = part(phi->getIncomingValue(incoming), index);
            merged->addIncoming(value, phi->getIncomingBlock(incoming));
        }
        return merged;
    }
    llvm::Value* result;
    if (auto* inserted = llvm::dyn_cast<llvm::InsertValueInst>(tuple)) {
        result = inserted->getIndices().front() == index ? inserted->getInsertedValueOperand() : part(inserted->getAggregateOperand(), index);
    } else if (auto* select = llvm::dyn_cast<llvm::SelectInst>(tuple)) {
        result = llvm::SelectInst::Create(select->getCondition(), part(select->getTrueValue(), index), part(select->getFalseValue(), index), "", select->getIterator());
    } else if (auto* freeze = llvm::dyn_cast<llvm::FreezeInst>(tuple)) {
        result = new llvm::FreezeInst(part(freeze->getOperand(0), index), "", freeze->getIterator());
    } else {
        result = llvm::ExtractValueInst::Create(tuple, index, "", insertionPointAfter(tuple, function_));
    }
    parts_[{tuple, index}] = result;
    return result;
}

}
