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
constexpr char kProtocolPrefix[] = "kniprot_";
constexpr char kObjectiveSections[] = "__DATA,__objc_";

llvm::StringRef symbolOf(const llvm::Function& placeholder) { return placeholder.getName().split('#').first; }

llvm::Function* findTarget(llvm::Module& library, llvm::StringRef symbol) {
    auto* pointer = library.getNamedGlobal(symbol);
    if (!pointer) pointer = library.getNamedGlobal(("\1" + symbol).str());
    if (!pointer) return symbol.starts_with(kProtocolPrefix) ? library.getFunction(symbol) : nullptr;
    return pointer->hasInitializer() ? llvm::dyn_cast<llvm::Function>(pointer->getInitializer()->stripPointerCasts()) : nullptr;
}

void forgetUsed(llvm::Module& library) {
    for (auto* name : {"llvm.used", "llvm.compiler.used"}) {
        if (auto* list = library.getNamedGlobal(name)) list->eraseFromParent();
    }
}

void eraseOwnershipMarks(llvm::Module& module) {
    for (auto id : {llvm::Intrinsic::objc_clang_arc_noop_use, llvm::Intrinsic::objc_clang_arc_use}) {
        auto* mark = llvm::Intrinsic::getDeclarationIfExists(&module, id);
        if (!mark) continue;
        for (auto* user : llvm::make_early_inc_range(mark->users())) llvm::cast<llvm::CallInst>(user)->eraseFromParent();
        mark->eraseFromParent();
    }
}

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

llvm::Value* copyWords(llvm::IRBuilder<>& builder, llvm::Value* value, llvm::Type* type) {
    auto& layout = builder.GetInsertBlock()->getDataLayout();
    if (layout.getTypeStoreSize(value->getType()) != layout.getTypeStoreSize(type)) return nullptr;
    auto& start = builder.GetInsertBlock()->getParent()->getEntryBlock();
    llvm::IRBuilder<> entry(&start, start.getFirstInsertionPt());
    auto* memory = entry.CreateAlloca(type);
    builder.CreateStore(value, memory);
    return builder.CreateLoad(type, memory);
}

llvm::Value* adapt(llvm::IRBuilder<>& builder, llvm::Value* value, llvm::Type* type) {
    auto* source = value->getType();
    if (source == type) return value;
    if (source->isVoidTy() || type->isVoidTy() || source->isAggregateType() != type->isAggregateType()) return nullptr;
    if (!type->isAggregateType()) return adaptWord(builder, value, type);
    bool isPair = source->isStructTy() && type->isStructTy() && source->getStructNumElements() == type->getStructNumElements();
    if (!isPair) return copyWords(builder, value, type);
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
    for (auto& binding : bindings_) {
        if (!binding.target) binding.target = declare(*binding.placeholder);
        if (auto error = redirect(binding); !error.empty()) return error;
    }
    if (module_.getTargetTriple().isOSBinFormatELF()) importDirectly();
    if (module_.getTargetTriple().isOSBinFormatMachO()) eraseOwnershipMarks(module_);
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
    if (module_.getTargetTriple().isOSBinFormatMachO()) forgetUsed(source);
    std::vector<std::pair<Binding*, std::string>> found;
    for (auto& binding : bindings_) {
        auto symbol = symbolOf(*binding.placeholder);
        auto* target = findTarget(source, symbol);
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
        auto* variable = llvm::dyn_cast<llvm::GlobalVariable>(&value);
        if (variable && variable->getSection().contains(kObjectiveSections)) variable->setExternallyInitialized(true);
        auto* function = llvm::dyn_cast<llvm::Function>(&value);
        if (!function || !callsVariadic(*function)) continue;
        function->removeFnAttr(llvm::Attribute::AlwaysInline);
        function->addFnAttr(llvm::Attribute::NoInline);
    }
}

llvm::Function* ForeignLinker::declare(const llvm::Function& placeholder) {
    auto symbol = symbolOf(placeholder);
    if (auto* existing = module_.getFunction(symbol)) return existing;
    auto* function = llvm::Function::Create(placeholder.getFunctionType(), llvm::GlobalValue::ExternalLinkage, symbol, module_);
    function->setDoesNotThrow();
    return function;
}

std::string ForeignLinker::redirect(const Binding& binding) {
    auto& placeholder = *binding.placeholder;
    for (auto* user : llvm::make_early_inc_range(placeholder.users())) {
        if (auto error = rewrite(*llvm::cast<llvm::CallBase>(user), *llvm::cast<llvm::Function>(binding.target)); !error.empty()) return error;
    }
    placeholder.eraseFromParent();
    return {};
}

std::string ForeignLinker::rewrite(llvm::CallBase& call, llvm::Function& target) {
    auto* type = target.getFunctionType();
    std::string mismatch = "the call of " + target.getName().str() + " does not match its C signature";
    if (type->getNumParams() > call.arg_size() || (type->getNumParams() < call.arg_size() && !type->isVarArg())) return mismatch;
    llvm::IRBuilder<> builder(&call);
    llvm::SmallVector<llvm::Value*, 8> arguments;
    for (auto [index, argument] : llvm::enumerate(call.args())) {
        auto* value = index < type->getNumParams() ? adapt(builder, argument, type->getParamType(index)) : argument;
        if (!value) return mismatch;
        arguments.push_back(value);
    }
    llvm::CallBase* replacement;
    if (auto* invoke = llvm::dyn_cast<llvm::InvokeInst>(&call)) {
        replacement = builder.CreateInvoke(&target, invoke->getNormalDest(), invoke->getUnwindDest(), arguments);
        builder.SetInsertPoint(invoke->getNormalDest(), invoke->getNormalDest()->getFirstInsertionPt());
    } else {
        replacement = builder.CreateCall(&target, arguments);
    }
    auto attributes = target.getAttributes();
    replacement->setAttributes(attributes.removeFnAttributes(module_.getContext()));
    for (unsigned index = type->getNumParams(); index < call.arg_size(); ++index) {
        replacement->addParamAttrs(index, llvm::AttrBuilder(module_.getContext(), call.getAttributes().getParamAttrs(index)));
    }
    if (!call.use_empty()) {
        auto* value = adapt(builder, replacement, call.getType());
        if (!value) return mismatch;
        call.replaceAllUsesWith(value);
    }
    call.eraseFromParent();
    return {};
}

}
