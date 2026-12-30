#include "ForeignTransitions.h"

#include "Format.h"
#include "llvm/Analysis/CFG.h"
#include "llvm/IR/InstIterator.h"
#include "llvm/IR/IntrinsicInst.h"
#include "llvm/Transforms/Utils/BuildLibCalls.h"

namespace sora {

ForeignTransitions::ForeignTransitions(llvm::Module& module, bool collects)
    : module_(module), collects_(collects), state_(module), libraryFunctions_(module.getTargetTriple()), library_(libraryFunctions_) {}

void ForeignTransitions::place() {
    std::vector<llvm::CallBase*> calls;
    std::vector<llvm::Function*> callbacks;
    for (auto& function : module_) {
        if (function.hasFnAttribute(kCallbackName) && !function.isDeclaration()) callbacks.push_back(&function);
        if (!collects_ || !function.hasGC()) continue;
        for (auto& instruction : llvm::instructions(function)) {
            auto* call = llvm::dyn_cast<llvm::CallBase>(&instruction);
            if (call && isForeign(*call)) calls.push_back(call);
        }
    }
    for (auto* call : calls) route(*call);
    for (auto* callback : callbacks) wrapCallback(*callback);
}

bool ForeignTransitions::isForeign(const llvm::CallBase& call) const {
    if (call.hasFnAttr(kForeignName)) return true;
    auto* callee = call.getCalledFunction();
    if (!callee) return false;
    return !callee->isIntrinsic() && !callee->hasFnAttribute(kOwnName);
}

bool ForeignTransitions::isQuick(llvm::Function& function) {
    if (function.isIntrinsic()) return true;
    auto [entry, isNew] = quick_.try_emplace(&function, false);
    if (!isNew) return entry->second;
    bool result;
    if (function.isDeclaration()) {
        llvm::inferNonMandatoryLibFuncAttrs(function, library_);
        result = !function.isVarArg() && function.hasFnAttribute(llvm::Attribute::NoCallback) &&
                 (function.onlyAccessesInaccessibleMemOrArgMem() || function.doesNotAccessMemory());
    } else {
        result = !function.isVarArg() && !function.hasFnAttribute(kOwnName) && hasQuickBody(function);
    }
    if (result) function.addFnAttr(kLeafName);
    quick_[&function] = result;
    return result;
}

bool ForeignTransitions::hasQuickBody(llvm::Function& function) {
    llvm::SmallVector<std::pair<const llvm::BasicBlock*, const llvm::BasicBlock*>> loops;
    llvm::FindFunctionBackedges(function, loops);
    if (!loops.empty()) return false;
    return llvm::all_of(llvm::instructions(function), [this](llvm::Instruction& instruction) {
        auto* call = llvm::dyn_cast<llvm::CallBase>(&instruction);
        return !call || (call->getCalledFunction() && isQuick(*call->getCalledFunction()));
    });
}

void ForeignTransitions::route(llvm::CallBase& call) {
    auto* callee = call.getCalledFunction();
    if (callee && isQuick(*callee)) return;
    llvm::SmallVector<llvm::Type*, 8> types;
    llvm::SmallVector<llvm::Value*, 8> arguments(call.args());
    for (auto* argument : arguments) types.push_back(argument->getType());
    if (!callee) {
        types.push_back(call.getCalledOperand()->getType());
        arguments.push_back(call.getCalledOperand());
    }
    auto* target = wrapper(call, llvm::FunctionType::get(call.getType(), types, false));
    llvm::IRBuilder<> builder(&call);
    llvm::CallBase* replacement;
    if (auto* invoke = llvm::dyn_cast<llvm::InvokeInst>(&call)) {
        replacement = builder.CreateInvoke(target, invoke->getNormalDest(), invoke->getUnwindDest(), arguments);
    } else {
        replacement = builder.CreateCall(target, arguments);
    }
    call.replaceAllUsesWith(replacement);
    call.eraseFromParent();
}

llvm::Function* ForeignTransitions::wrapper(llvm::CallBase& call, llvm::FunctionType* type) {
    auto* callee = call.getCalledFunction();
    auto*& function = wrappers_[{callee, type, call.getFunctionType(), call.getAttributes().getRawPointer()}];
    if (function) return function;
    auto name = "outside:" + (callee ? callee->getName().str() : std::string("pointer"));
    function = llvm::Function::Create(type, llvm::GlobalValue::InternalLinkage, name, module_);
    function->addFnAttr(llvm::Attribute::NoInline);
    function->addFnAttr(llvm::Attribute::NoUnwind);
    function->setUWTableKind(llvm::UWTableKind::Default);
    llvm::SmallVector<llvm::Value*, 8> arguments;
    for (auto& argument : function->args()) arguments.push_back(&argument);
    llvm::Value* target = callee;
    if (!callee) target = arguments.pop_back_val();
    llvm::IRBuilder<> builder(llvm::BasicBlock::Create(module_.getContext(), "", function));
    auto* end = type->getReturnType()->isVoidTy() ? builder.CreateRetVoid() : nullptr;
    if (end) builder.SetInsertPoint(end);
    state_.leave(builder);
    auto* result = builder.CreateCall(call.getFunctionType(), target, arguments);
    result->setAttributes(call.getAttributes());
    result->setTailCallKind(llvm::CallInst::TCK_NoTail);
    if (!end) builder.SetInsertPoint(builder.CreateRet(result));
    state_.enter(builder);
    return function;
}

void ForeignTransitions::wrapCallback(llvm::Function& function) {
    auto name = function.getName().str();
    function.setName("inside:" + name);
    auto* entry = llvm::Function::Create(function.getFunctionType(), function.getLinkage(), name, module_);
    entry->setAttributes(function.getAttributes());
    entry->removeFnAttr(kCallbackName);
    entry->addFnAttr(kOwnName);
    entry->setUWTableKind(llvm::UWTableKind::Default);
    entry->setDSOLocal(function.isDSOLocal());
    function.replaceUsesWithIf(entry, [](llvm::Use& use) {
        auto* call = llvm::dyn_cast<llvm::CallBase>(use.getUser());
        return !call || !call->isCallee(&use);
    });
    function.setLinkage(llvm::GlobalValue::InternalLinkage);
    llvm::IRBuilder<> builder(llvm::BasicBlock::Create(module_.getContext(), "", entry));
    auto* saved = builder.CreateAlloca(llvm::ArrayType::get(builder.getInt64Ty(), 5));
    llvm::SmallVector<llvm::Value*, 8> arguments;
    for (auto& argument : entry->args()) arguments.push_back(&argument);
    builder.CreateCall(state_.runtimeFunction("sora_enter_callback", builder.getPtrTy()), saved);
    auto* result = builder.CreateCall(&function, arguments);
    result->setAttributes(function.getAttributes().removeFnAttributes(module_.getContext()));
    builder.CreateCall(state_.runtimeFunction("sora_leave_callback", builder.getPtrTy()), saved);
    if (function.getReturnType()->isVoidTy()) builder.CreateRetVoid();
    else builder.CreateRet(result);
}

}
