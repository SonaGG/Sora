#include "Contexts.h"

#include "Allocations.h"
#include "Format.h"
#include "llvm/IR/InstIterator.h"

namespace sora {

namespace {

bool isReader(const llvm::Value& value) {
    auto* call = llvm::dyn_cast<llvm::CallInst>(&value);
    return call && call->getCalledFunction() && call->getCalledFunction()->hasFnAttribute(kContextName);
}

const llvm::Value& withoutEncoding(const llvm::Value& value) {
    return isCallTo(value, kEncodeName) ? *llvm::cast<llvm::CallInst>(value).getArgOperand(0) : value;
}

llvm::Value* contextOf(const llvm::Value& object) {
    if (!isCallTo(object, kNewName)) return nullptr;
    for (auto* user : object.users()) {
        auto* address = llvm::dyn_cast<llvm::GetElementPtrInst>(user);
        if (!address || !address->hasAllConstantIndices()) continue;
        for (auto* access : address->users()) {
            auto* store = llvm::dyn_cast<llvm::StoreInst>(access);
            if (store && store->getPointerOperand() == address && isContext(*store->getValueOperand())) {
                return const_cast<llvm::Value*>(&withoutEncoding(*store->getValueOperand()));
            }
        }
    }
    return nullptr;
}

}

bool isContext(const llvm::Value& value) { return isReader(withoutEncoding(value)); }

llvm::Value* copyContext(llvm::IRBuilder<>& builder, const llvm::Value& context) {
    auto* copy = llvm::cast<llvm::CallInst>(&context)->clone();
    if (!isReader(context)) copy->setOperand(0, copyContext(builder, *copy->getOperand(0)));
    return builder.Insert(copy);
}

bool forwardContexts(llvm::Function& function) {
    bool isChanged = false;
    for (auto& instruction : llvm::make_early_inc_range(llvm::instructions(function))) {
        if (!isReader(instruction)) continue;
        auto* context = contextOf(*llvm::cast<llvm::CallInst>(instruction).getArgOperand(0));
        if (!context) continue;
        llvm::IRBuilder<> builder(&instruction);
        instruction.replaceAllUsesWith(copyContext(builder, *context));
        instruction.eraseFromParent();
        isChanged = true;
    }
    return isChanged;
}

}
