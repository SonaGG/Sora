#include "Holds.h"

#include "Format.h"
#include "llvm/ADT/MapVector.h"
#include "llvm/ADT/SetVector.h"
#include "llvm/IR/IRBuilder.h"
#include "llvm/IR/InlineAsm.h"
#include "llvm/IR/Instructions.h"
#include "llvm/Transforms/Utils/SSAUpdater.h"

namespace sora {

namespace {

using Blocks = llvm::SmallSetVector<llvm::BasicBlock*, 4>;
using Holds = llvm::MapVector<llvm::Value*, Blocks>;

void use(llvm::Value& value, llvm::ReturnInst& exit) {
    llvm::IRBuilder<> builder(&exit);
    auto* type = llvm::FunctionType::get(builder.getVoidTy(), {value.getType()}, false);
    auto* call = builder.CreateCall(llvm::InlineAsm::get(type, "", "r", true), &value);
    call->addFnAttr(llvm::Attribute::get(builder.getContext(), kLeafName));
    call->setDoesNotThrow();
    call->setMemoryEffects(llvm::MemoryEffects::inaccessibleMemOnly() | llvm::MemoryEffects::argMemOnly(llvm::ModRefInfo::Ref));
}

void holdUntilReturn(llvm::Value& value, const Blocks& blocks, llvm::ArrayRef<llvm::ReturnInst*> returns) {
    llvm::SSAUpdater updater;
    updater.Initialize(value.getType(), "held");
    auto& entry = returns.front()->getFunction()->getEntryBlock();
    updater.AddAvailableValue(&entry, llvm::Constant::getNullValue(value.getType()));
    for (auto* block : blocks) updater.AddAvailableValue(block, &value);
    for (auto* exit : returns) {
        auto* held = updater.GetValueAtEndOfBlock(exit->getParent());
        if (!llvm::isa<llvm::Constant>(held)) use(*held, *exit);
    }
}

void expand(llvm::Function& function, const Holds& holds) {
    llvm::SmallVector<llvm::ReturnInst*, 4> returns;
    for (auto& block : function) {
        if (auto* exit = llvm::dyn_cast<llvm::ReturnInst>(block.getTerminator())) returns.push_back(exit);
    }
    if (returns.empty()) return;
    for (auto& [value, blocks] : holds) holdUntilReturn(*value, blocks, returns);
}

}

void expandHolds(llvm::Module& module) {
    auto* hold = module.getFunction(kHoldName);
    if (!hold) return;
    llvm::MapVector<llvm::Function*, Holds> functions;
    for (auto* user : llvm::make_early_inc_range(hold->users())) {
        auto* call = llvm::cast<llvm::CallInst>(user);
        auto* value = call->getArgOperand(0);
        if (!llvm::isa<llvm::Constant>(value)) functions[call->getFunction()][value].insert(call->getParent());
        call->eraseFromParent();
    }
    hold->eraseFromParent();
    for (auto& [function, holds] : functions) expand(*function, holds);
}

}
