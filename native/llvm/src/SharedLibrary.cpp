#include "SharedLibrary.h"

#include "Format.h"
#include "ImageAddresses.h"
#include "llvm/IR/IRBuilder.h"

namespace sora {

namespace {

constexpr llvm::StringLiteral kExport("export:");

llvm::Function* resolver(llvm::Module& module, llvm::Function& function, llvm::StringRef name) {
    auto* pointer = llvm::PointerType::get(module.getContext(), 0);
    auto publish = module.getOrInsertFunction("sora_publish", pointer, pointer);
    llvm::cast<llvm::GlobalValue>(publish.getCallee())->setDSOLocal(true);
    auto* type = llvm::FunctionType::get(pointer, false);
    auto* result = llvm::Function::Create(type, llvm::GlobalValue::InternalLinkage, "resolve:" + name, module);
    result->setDoesNotThrow();
    llvm::IRBuilder<> builder(llvm::BasicBlock::Create(module.getContext(), "", result));
    builder.CreateRet(builder.CreateCall(publish, {&function}));
    return result;
}

void forward(llvm::Module& module, llvm::Function& function, llvm::StringRef name) {
    auto* target = new llvm::GlobalVariable(module, function.getType(), false, llvm::GlobalValue::InternalLinkage, &function, "target:" + name);
    auto* entry = llvm::Function::Create(function.getFunctionType(), llvm::GlobalValue::ExternalLinkage, name, module);
    entry->setAttributes(function.getAttributes());
    entry->setCallingConv(function.getCallingConv());
    llvm::IRBuilder<> builder(llvm::BasicBlock::Create(module.getContext(), "", entry));
    llvm::SmallVector<llvm::Value*> arguments;
    for (auto& argument : entry->args()) arguments.push_back(&argument);
    auto* call = builder.CreateCall(function.getFunctionType(), builder.CreateLoad(function.getType(), target, true), arguments);
    call->setAttributes(function.getAttributes());
    call->setCallingConv(function.getCallingConv());
    call->setTailCallKind(llvm::CallInst::TCK_MustTail);
    if (call->getType()->isVoidTy()) builder.CreateRetVoid();
    else builder.CreateRet(call);
}

void publish(llvm::Module& module, llvm::Function& function) {
    auto name = function.getName().drop_front(kExport.size()).str();
    if (referenceBase(module)) return forward(module, function, name);
    if (!module.getTargetTriple().isOSBinFormatELF()) return function.setName(name);
    llvm::GlobalIFunc::create(function.getFunctionType(), 0, llvm::GlobalValue::ExternalLinkage, name, resolver(module, function, name), &module);
}

}

void prepareSharedLibrary(llvm::Module& module) {
    for (auto* name : {kThreadName, kCellsName}) {
        if (auto* variable = module.getNamedGlobal(name)) variable->setThreadLocalMode(llvm::GlobalValue::InitialExecTLSModel);
    }
    llvm::SmallVector<llvm::Function*> exports;
    for (auto& function : module) {
        if (!function.isDeclaration() && function.getName().starts_with(kExport)) exports.push_back(&function);
    }
    for (auto* function : exports) publish(module, *function);
}

}
