#include "ReferenceWidening.h"

#include "Format.h"
#include "llvm/IR/IRBuilder.h"

namespace sora {

llvm::BasicBlock::iterator insertionPointAfter(llvm::Value* value, llvm::Function& function) {
    if (auto* instruction = llvm::dyn_cast<llvm::Instruction>(value)) return *instruction->getInsertionPointAfterDef();
    return function.getEntryBlock().getFirstInsertionPt();
}

void ReferenceWidening::run() {
    collect();
    if (narrow_.empty()) return;
    for (auto* narrow : narrow_) wide_[narrow] = create(*narrow);
    for (auto* narrow : narrow_) connect(*narrow);
    for (auto* narrow : narrow_) replace(*narrow);
    for (auto* narrow : narrow_) narrow->replaceAllUsesWith(llvm::PoisonValue::get(narrow->getType()));
    for (auto* narrow : narrow_) narrow->eraseFromParent();
}

void ReferenceWidening::add(llvm::Value* value) {
    if (llvm::isa<llvm::PHINode, llvm::SelectInst, llvm::FreezeInst>(value)) narrow_.insert(llvm::cast<llvm::Instruction>(value));
}

void ReferenceWidening::collect() {
    if (decode_) {
        for (auto* user : decode_->users()) {
            auto* call = llvm::cast<llvm::CallInst>(user);
            if (call->getFunction() == &function_) add(call->getArgOperand(0));
        }
    }
    if (encode_) {
        for (auto* user : encode_->users()) {
            if (llvm::cast<llvm::CallInst>(user)->getFunction() != &function_) continue;
            for (auto* consumer : user->users()) add(consumer);
        }
    }
    for (size_t index = 0; index < narrow_.size(); ++index) {
        auto* narrow = narrow_[index];
        for (auto& operand : narrow->operands()) {
            if (operand->getType() == narrow->getType()) add(operand);
        }
        for (auto* user : narrow->users()) add(user);
    }
}

llvm::Instruction* ReferenceWidening::create(llvm::Instruction& narrow) {
    llvm::IRBuilder<> builder(&narrow);
    auto* type = builder.getPtrTy(kManagedAddressSpace);
    if (auto* phi = llvm::dyn_cast<llvm::PHINode>(&narrow)) return builder.CreatePHI(type, phi->getNumIncomingValues());
    auto* empty = llvm::ConstantPointerNull::get(type);
    if (auto* select = llvm::dyn_cast<llvm::SelectInst>(&narrow)) {
        return llvm::SelectInst::Create(select->getCondition(), empty, empty, "", narrow.getIterator());
    }
    return new llvm::FreezeInst(empty, "", narrow.getIterator());
}

void ReferenceWidening::connect(llvm::Instruction& narrow) {
    auto* wide = llvm::cast<llvm::Instruction>(wide_[&narrow]);
    if (auto* phi = llvm::dyn_cast<llvm::PHINode>(&narrow)) {
        for (auto [value, block] : llvm::zip(phi->incoming_values(), phi->blocks())) {
            llvm::cast<llvm::PHINode>(wide)->addIncoming(widen(value), block);
        }
        return;
    }
    for (unsigned index = llvm::isa<llvm::SelectInst>(narrow) ? 1 : 0; index < narrow.getNumOperands(); ++index) {
        wide->setOperand(index, widen(narrow.getOperand(index)));
    }
}

void ReferenceWidening::replace(llvm::Instruction& narrow) {
    auto* wide = wide_[&narrow];
    llvm::CallInst* encoded = nullptr;
    for (auto& use : llvm::make_early_inc_range(narrow.uses())) {
        auto* user = llvm::cast<llvm::Instruction>(use.getUser());
        if (narrow_.contains(user)) continue;
        auto* call = llvm::dyn_cast<llvm::CallInst>(user);
        if (call && decode_ && call->getCalledFunction() == decode_) {
            call->replaceAllUsesWith(wide);
            call->eraseFromParent();
            continue;
        }
        if (!encoded) encoded = llvm::CallInst::Create(encode_, wide, "", insertionPointAfter(wide, function_));
        use.set(encoded);
    }
}

llvm::Value* ReferenceWidening::widen(llvm::Value* value) {
    auto*& wide = wide_[value];
    if (wide) return wide;
    auto* type = llvm::PointerType::get(function_.getContext(), kManagedAddressSpace);
    auto* call = llvm::dyn_cast<llvm::CallInst>(value);
    if (call && encode_ && call->getCalledFunction() == encode_) return wide = call->getArgOperand(0);
    if (llvm::isa<llvm::PoisonValue>(value)) return wide = llvm::PoisonValue::get(type);
    if (llvm::isa<llvm::UndefValue>(value)) return wide = llvm::UndefValue::get(type);
    auto* constant = llvm::dyn_cast<llvm::ConstantInt>(value);
    if (constant && constant->isZero()) return wide = llvm::ConstantPointerNull::get(type);
    return wide = llvm::CallInst::Create(decode_, value, "", insertionPointAfter(value, function_));
}

}
