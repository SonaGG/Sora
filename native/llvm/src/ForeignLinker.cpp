#include "ForeignLinker.h"

#include "Format.h"
#include "llvm/Bitcode/BitcodeReader.h"
#include "llvm/IR/IRBuilder.h"
#include "llvm/IR/InstIterator.h"
#include "llvm/IR/IntrinsicInst.h"
#include "llvm/Linker/Linker.h"

namespace sora {

namespace {

constexpr char kPrefix[] = "foreign:";

llvm::StringRef symbolOf(const llvm::Function& placeholder) { return placeholder.getName().split('#').first; }

bool callsVariadic(llvm::Function& function) {
    return llvm::any_of(llvm::instructions(function), [](llvm::Instruction& instruction) {
        auto* call = llvm::dyn_cast<llvm::CallBase>(&instruction);
        return call && !llvm::isa<llvm::IntrinsicInst>(call) && call->getFunctionType()->isVarArg();
    });
}

llvm::Value* adaptWord(llvm::IRBuilder<>& builder, llvm::Value* value, llvm::Type* type) {
    auto& layout = builder.GetInsertBlock()->getDataLayout();
    auto* bits = builder.CreateBitOrPointerCast(value, builder.getIntNTy(layout.getTypeSizeInBits(value->getType())));
    return builder.CreateBitOrPointerCast(builder.CreateIntCast(bits, builder.getIntNTy(layout.getTypeSizeInBits(type)), false), type);
}

llvm::Value* adapt(llvm::IRBuilder<>& builder, llvm::Value* value, llvm::Type* type) {
    auto* source = value->getType();
    if (source == type) return value;
    if (source->isVoidTy() || type->isVoidTy() || source->isStructTy() != type->isStructTy()) return nullptr;
    if (!type->isStructTy()) return adaptWord(builder, value, type);
    if (source->getStructNumElements() != type->getStructNumElements()) return nullptr;
    llvm::Value* result = llvm::PoisonValue::get(type);
    for (unsigned index = 0; index < type->getStructNumElements(); ++index) {
        auto* word = adaptWord(builder, builder.CreateExtractValue(value, index), type->getStructElementType(index));
        result = builder.CreateInsertValue(result, word, index);
    }
    return result;
}

}

ForeignLinker::ForeignLinker(llvm::Module& module) : module_(module) {
    for (auto& function : module) {
        if (function.hasFnAttribute(kForeignName)) bindings_.push_back({&function, nullptr});
    }
}

std::string ForeignLinker::link(llvm::ArrayRef<SoraBitcode> libraries) {
    if (bindings_.empty()) return {};
    for (const auto& library : libraries) {
        if (auto error = linkLibrary(library); !error.empty()) return error;
    }
    for (const auto& binding : bindings_) {
        if (auto error = redirect(binding); !error.empty()) return error;
    }
    if (module_.getTargetTriple().isOSBinFormatELF()) importDirectly();
    return {};
}

void ForeignLinker::importDirectly() {
    for (auto& function : module_) {
        if (function.isDeclaration() && !function.isIntrinsic() && !function.isDSOLocal()) function.addFnAttr(llvm::Attribute::NonLazyBind);
    }
}

std::string ForeignLinker::linkLibrary(const SoraBitcode& library) {
    llvm::MemoryBufferRef buffer({reinterpret_cast<const char*>(library.data), library.size}, "library");
    auto parsed = llvm::getLazyBitcodeModule(buffer, module_.getContext());
    if (!parsed) return llvm::toString(parsed.takeError());
    auto& source = **parsed;
    source.setTargetTriple(module_.getTargetTriple());
    source.setDataLayout(module_.getDataLayout());
    std::vector<std::pair<Binding*, std::string>> found;
    for (auto& binding : bindings_) {
        auto symbol = symbolOf(*binding.placeholder);
        auto* pointer = source.getNamedGlobal(symbol);
        if (!pointer || !pointer->hasInitializer()) continue;
        auto* target = llvm::dyn_cast<llvm::Function>(pointer->getInitializer()->stripPointerCasts());
        if (!target) continue;
        if (!target->isDeclaration() && !target->getName().starts_with(kPrefix)) {
            target->setName(kPrefix + symbol);
            target->setLinkage(llvm::GlobalValue::ExternalLinkage);
        }
        module_.getOrInsertFunction(target->getName(), target->getFunctionType(), target->getAttributes());
        found.push_back({&binding, target->getName().str()});
    }
    if (found.empty()) return {};
    defined_.clear();
    for (auto& value : module_.global_values()) {
        if (!value.isDeclaration()) defined_.insert(&value);
    }
    if (llvm::Linker::linkModules(module_, std::move(*parsed), llvm::Linker::LinkOnlyNeeded)) return "cannot link a C library's bitcode";
    for (auto& [binding, name] : found) binding->target = module_.getFunction(name);
    internalize();
    return {};
}

void ForeignLinker::internalize() {
    for (auto& value : module_.global_values()) {
        if (value.isDeclaration() || value.hasAppendingLinkage() || defined_.contains(&value)) continue;
        value.setLinkage(llvm::GlobalValue::InternalLinkage);
        value.setVisibility(llvm::GlobalValue::DefaultVisibility);
        value.setDLLStorageClass(llvm::GlobalValue::DefaultStorageClass);
        if (auto* object = llvm::dyn_cast<llvm::GlobalObject>(&value)) object->setComdat(nullptr);
        auto* function = llvm::dyn_cast<llvm::Function>(&value);
        if (!function || !callsVariadic(*function)) continue;
        function->removeFnAttr(llvm::Attribute::AlwaysInline);
        function->addFnAttr(llvm::Attribute::NoInline);
    }
}

std::string ForeignLinker::redirect(const Binding& binding) {
    auto& placeholder = *binding.placeholder;
    if (!binding.target) return ("no C function for " + symbolOf(placeholder)).str();
    for (auto* user : llvm::make_early_inc_range(placeholder.users())) {
        if (auto error = rewrite(*llvm::cast<llvm::CallBase>(user), *binding.target); !error.empty()) return error;
    }
    placeholder.eraseFromParent();
    return {};
}

std::string ForeignLinker::rewrite(llvm::CallBase& call, llvm::Function& target) {
    auto* callee = target.isVarArg() ? framed(call, target) : &target;
    auto* type = callee->getFunctionType();
    std::string mismatch = "the call of " + target.getName().str() + " does not match its C signature";
    if (type->getNumParams() != call.arg_size()) return mismatch;
    llvm::IRBuilder<> builder(&call);
    llvm::SmallVector<llvm::Value*, 8> arguments;
    for (auto [index, argument] : llvm::enumerate(call.args())) {
        auto* value = adapt(builder, argument, type->getParamType(index));
        if (!value) return mismatch;
        arguments.push_back(value);
    }
    llvm::CallBase* replacement;
    if (auto* invoke = llvm::dyn_cast<llvm::InvokeInst>(&call)) {
        replacement = builder.CreateInvoke(callee, invoke->getNormalDest(), invoke->getUnwindDest(), arguments);
        builder.SetInsertPoint(invoke->getNormalDest(), invoke->getNormalDest()->getFirstInsertionPt());
    } else {
        replacement = builder.CreateCall(callee, arguments);
    }
    auto attributes = callee->getAttributes();
    replacement->setAttributes(attributes.removeFnAttributes(module_.getContext()));
    if (!call.use_empty()) {
        auto* value = adapt(builder, replacement, call.getType());
        if (!value) return mismatch;
        call.replaceAllUsesWith(value);
    }
    call.eraseFromParent();
    return {};
}

llvm::Function* ForeignLinker::framed(llvm::CallBase& call, llvm::Function& target) {
    llvm::SmallVector<llvm::Type*, 8> types;
    for (auto& argument : call.args()) types.push_back(argument->getType());
    auto* type = llvm::FunctionType::get(target.getReturnType(), types, false);
    auto name = "call:" + target.getName().str();
    for (auto* parameter : types) name += ":" + std::to_string(parameter->getTypeID()) + "." + std::to_string(parameter->getScalarSizeInBits());
    auto attributes = target.getAttributes();
    for (unsigned index = 0; index < call.arg_size(); ++index) {
        auto* structure = call.getParamByValType(index);
        if (!structure) continue;
        attributes = attributes.addParamAttributes(module_.getContext(), index, llvm::AttrBuilder(module_.getContext(), call.getAttributes().getParamAttrs(index)));
        name += "." + std::to_string(index) + "." + std::to_string(module_.getDataLayout().getTypeAllocSize(structure).getFixedValue());
    }
    if (auto* existing = module_.getFunction(name)) return existing;
    auto* function = llvm::Function::Create(type, llvm::GlobalValue::InternalLinkage, name, module_);
    function->setAttributes(attributes.removeFnAttributes(module_.getContext()));
    function->addFnAttr(llvm::Attribute::NoInline);
    function->setUWTableKind(llvm::UWTableKind::Default);
    llvm::IRBuilder<> builder(llvm::BasicBlock::Create(module_.getContext(), "", function));
    llvm::SmallVector<llvm::Value*, 8> arguments;
    for (auto& argument : function->args()) arguments.push_back(&argument);
    auto* result = builder.CreateCall(target.getFunctionType(), &target, arguments);
    result->setAttributes(attributes.removeFnAttributes(module_.getContext()));
    if (type->getReturnType()->isVoidTy()) builder.CreateRetVoid();
    else builder.CreateRet(result);
    return function;
}

}
