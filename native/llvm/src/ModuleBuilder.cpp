#include "ModuleBuilder.h"

#include "FunctionBuilder.h"
#include "llvm/IR/Constants.h"
#include "llvm/IR/MDBuilder.h"
#include "llvm/Support/Endian.h"

namespace sora {

namespace {

llvm::GlobalValue::LinkageTypes linkageOf(bool exported, bool available) {
    if (available) return llvm::GlobalValue::AvailableExternallyLinkage;
    return exported ? llvm::GlobalValue::ExternalLinkage : llvm::GlobalValue::InternalLinkage;
}

}

llvm::AttrBuilder passedByValue(llvm::LLVMContext& context, uint32_t size, uint32_t alignment) {
    llvm::AttrBuilder attributes(context);
    auto* type = llvm::ArrayType::get(llvm::Type::getInt8Ty(context), size);
    if (alignment) {
        attributes.addByValAttr(type);
        attributes.addAlignmentAttr(alignment);
    } else {
        attributes.addStructRetAttr(type);
    }
    return attributes;
}

ModuleBuilder::ModuleBuilder(llvm::LLVMContext& context, Reader& reader, bool debuggable)
    : context_(context), reader_(reader), debuggable_(debuggable) {
    types_[static_cast<size_t>(Type::Void)] = llvm::Type::getVoidTy(context);
    types_[static_cast<size_t>(Type::I1)] = llvm::Type::getInt1Ty(context);
    types_[static_cast<size_t>(Type::I8)] = llvm::Type::getInt8Ty(context);
    types_[static_cast<size_t>(Type::I16)] = llvm::Type::getInt16Ty(context);
    types_[static_cast<size_t>(Type::I32)] = llvm::Type::getInt32Ty(context);
    types_[static_cast<size_t>(Type::I64)] = llvm::Type::getInt64Ty(context);
    types_[static_cast<size_t>(Type::F32)] = llvm::Type::getFloatTy(context);
    types_[static_cast<size_t>(Type::F64)] = llvm::Type::getDoubleTy(context);
    types_[static_cast<size_t>(Type::Ref)] = llvm::PointerType::get(context, kManagedAddressSpace);
    types_[static_cast<size_t>(Type::Ptr)] = llvm::PointerType::get(context, 0);
    types_[static_cast<size_t>(Type::Narrow)] = llvm::PointerType::get(context, kNarrowAddressSpace);
    types_[static_cast<size_t>(Type::Vector)] = llvm::FixedVectorType::get(llvm::Type::getFloatTy(context), 4);
    auto* integer = type(Type::I64);
    auto* floating = type(Type::F64);
    types_[static_cast<size_t>(Type::I64I64)] = llvm::StructType::get(integer, integer);
    types_[static_cast<size_t>(Type::I64F64)] = llvm::StructType::get(integer, floating);
    types_[static_cast<size_t>(Type::F64I64)] = llvm::StructType::get(floating, integer);
    types_[static_cast<size_t>(Type::F64F64)] = llvm::StructType::get(floating, floating);
    types_[static_cast<size_t>(Type::I64x2)] = llvm::ArrayType::get(integer, 2);
    for (uint32_t count = 2; count <= 4; ++count) {
        types_[static_cast<size_t>(Type::F32x2) + count - 2] = llvm::ArrayType::get(type(Type::F32), count);
        types_[static_cast<size_t>(Type::F64x2) + count - 2] = llvm::ArrayType::get(floating, count);
    }
}

std::unique_ptr<llvm::Module> ModuleBuilder::build(const llvm::Triple& triple, const llvm::DataLayout& layout) {
    if (reader_.word() != kMagic || reader_.word() != kFormatVersion) return nullptr;
    module_ = std::make_unique<llvm::Module>(reader_.string(), context_);
    module_->setTargetTriple(triple);
    module_->setDataLayout(layout.getStringRepresentation() + "-ni:1:270");
    std::vector<llvm::StringRef> symbols(reader_.word());
    for (auto& symbol : symbols) symbol = reader_.string();
    if (!symbols.empty() && !reader_.failed()) debug_ = std::make_unique<DebugBuilder>(*module_, std::move(symbols), debuggable_);
    uint32_t globalCount = reader_.word();
    uint32_t functionCount = reader_.word();
    declareIntrinsics();
    std::vector<GlobalRecord> globals;
    for (uint32_t index = 0; index < globalCount && !reader_.failed(); ++index) {
        globals.push_back(GlobalRecord::read(reader_));
        if (!reader_.failed()) declareGlobal(globals.back());
    }
    records_.reserve(functionCount);
    functions_.reserve(functionCount);
    for (uint32_t index = 0; index < functionCount && !reader_.failed(); ++index) {
        records_.push_back(FunctionRecord::read(reader_));
        if (!reader_.failed()) declare(records_.back());
    }
    if (reader_.failed()) return nullptr;
    for (uint32_t index = 0; index < globalCount; ++index) {
        if (!(globals[index].flags & kImportedData)) globals_[index]->setInitializer(initializer(globals[index]));
    }
    for (uint32_t index = 0; index < functionCount; ++index) {
        if (!records_[index].blockStarts.empty()) FunctionBuilder(*this, records_[index], *functions_[index]).build();
    }
    if (debug_) debug_->finish();
    return std::move(module_);
}

void ModuleBuilder::declareIntrinsics() {
    decode_ = declareConversion(kDecodeName, type(Type::Ref), type(Type::Narrow));
    encode_ = declareConversion(kEncodeName, type(Type::Narrow), type(Type::Ref));
}

llvm::Function* ModuleBuilder::declareConversion(const char* name, llvm::Type* result, llvm::Type* argument) {
    auto* signature = llvm::FunctionType::get(result, {argument}, false);
    auto* function = llvm::Function::Create(signature, llvm::GlobalValue::ExternalLinkage, name, *module_);
    function->setDoesNotAccessMemory();
    function->setDoesNotThrow();
    function->setWillReturn();
    function->addFnAttr(kLeafName);
    function->addFnAttr(kOwnName);
    return function;
}

llvm::GlobalVariable* ModuleBuilder::thread() {
    if (!thread_) {
        auto model = llvm::GlobalValue::LocalExecTLSModel;
        thread_ = new llvm::GlobalVariable(*module_, llvm::ArrayType::get(type(Type::I64), 8), false, llvm::GlobalValue::ExternalLinkage,
                                           nullptr, kThreadName, nullptr, model);
        thread_->setAlignment(llvm::Align(module_->getTargetTriple().isOSWindows() ? 64 : 8));
        placeInProgram(*thread_);
    }
    return thread_;
}

void ModuleBuilder::placeInProgram(llvm::GlobalValue& value) const {
    if (module_->getTargetTriple().isOSBinFormatELF()) value.setDSOLocal(true);
}

void ModuleBuilder::extendArguments(llvm::Function& function) const {
    for (auto& argument : function.args()) {
        if (argument.getType()->isIntegerTy(8)) argument.addAttr(llvm::Attribute::SExt);
        else if (argument.getType()->isIntegerTy() && argument.getType()->getIntegerBitWidth() < 32) argument.addAttr(llvm::Attribute::ZExt);
    }
}

llvm::MDNode* ModuleBuilder::aliasTag(uint32_t group) {
    auto*& tag = aliasTags_[group];
    if (!tag) {
        llvm::MDBuilder builder(context_);
        if (!aliasRoot_) aliasRoot_ = builder.createTBAARoot("sora");
        auto* type = builder.createTBAAScalarTypeNode(std::to_string(group), aliasRoot_);
        tag = builder.createTBAAStructTagNode(type, type, 0);
    }
    return tag;
}

llvm::Function* ModuleBuilder::personality() {
    if (!personality_) {
        auto* signature = llvm::FunctionType::get(type(Type::I32), true);
        personality_ = llvm::Function::Create(signature, llvm::GlobalValue::ExternalLinkage, "sora_personality", *module_);
        placeInProgram(*personality_);
    }
    return personality_;
}

llvm::Type* ModuleBuilder::globalType(const GlobalRecord& record) {
    if (record.relocations.empty()) return llvm::ArrayType::get(type(Type::I8), record.bytes.size());
    llvm::SmallVector<llvm::Type*> fields;
    uint32_t position = 0;
    for (const auto& relocation : record.relocations) {
        fields.push_back(llvm::ArrayType::get(type(Type::I8), relocation.offset - position));
        fields.push_back(type(relocation.isShort() ? Type::I32 : Type::Ptr));
        position = relocation.end();
    }
    fields.push_back(llvm::ArrayType::get(type(Type::I8), record.bytes.size() - position));
    return llvm::StructType::get(context_, fields, true);
}

llvm::Constant* ModuleBuilder::initializer(const GlobalRecord& record) {
    if (record.relocations.empty()) return llvm::ConstantDataArray::getString(context_, record.bytes, false);
    llvm::SmallVector<llvm::Constant*> fields;
    uint32_t position = 0;
    for (const auto& relocation : record.relocations) {
        fields.push_back(llvm::ConstantDataArray::getString(context_, record.bytes.slice(position, relocation.offset), false));
        llvm::Constant* target = relocation.kind == RelocationKind::Function32
                                     ? static_cast<llvm::Constant*>(functions_[relocation.target])
                                     : globals_[relocation.target];
        if (relocation.isShort()) {
            target = llvm::ConstantExpr::getPtrToInt(target, type(Type::I64));
            uint32_t addend = llvm::support::endian::read32le(record.bytes.data() + relocation.offset);
            target = llvm::ConstantExpr::getAdd(target, llvm::ConstantInt::get(type(Type::I64), addend));
            target = llvm::ConstantExpr::getTrunc(target, type(Type::I32));
        }
        fields.push_back(target);
        position = relocation.end();
    }
    fields.push_back(llvm::ConstantDataArray::getString(context_, record.bytes.drop_front(position), false));
    return llvm::ConstantStruct::getAnon(context_, fields, true);
}

void ModuleBuilder::declareGlobal(const GlobalRecord& record) {
    bool exported = record.flags & kExportedData;
    bool available = record.flags & kAvailableData;
    auto linkage = linkageOf(exported, available);
    unsigned space = record.flags & kObjectData ? kManagedAddressSpace : 0;
    auto* global = new llvm::GlobalVariable(*module_, globalType(record), record.flags & kConstantData, linkage, nullptr, record.name,
                                            nullptr, llvm::GlobalValue::NotThreadLocal, space);
    global->setAlignment(llvm::Align(record.alignment));
    if (!exported && !(record.flags & kIdentityData)) global->setUnnamedAddr(llvm::GlobalValue::UnnamedAddr::Global);
    placeInProgram(*global);
    if (available || record.flags & kImportedData) global->setDSOLocal(true);
    globals_.push_back(global);
}

void ModuleBuilder::declare(const FunctionRecord& record) {
    llvm::SmallVector<llvm::Type*, 8> parameters;
    for (uint32_t parameter : record.parameterTypes) parameters.push_back(types_[parameter]);
    std::optional<ReturnLayout> results;
    if (record.returnType == Type::Tuple) {
        llvm::SmallVector<llvm::Type*, 8> parts;
        for (uint32_t result : record.results) parts.push_back(types_[result]);
        results.emplace(context_, parts, module_->getTargetTriple().isX86());
    }
    auto* signature = llvm::FunctionType::get(results ? results->type() : type(record.returnType), parameters, false);
    bool external = record.blockStarts.empty() || record.flags & kExported;
    bool available = record.flags & kAvailable;
    auto linkage = linkageOf(external, available);
    auto* function = llvm::Function::Create(signature, linkage, record.name, *module_);
    if (results) returnLayouts_.emplace(function, std::move(*results));
    for (size_t index = 0; index < record.copies.size(); index += 3) {
        function->addParamAttrs(record.copies[index], passedByValue(context_, record.copies[index + 1], record.copies[index + 2]));
    }
    if (!record.blockStarts.empty()) {
        function->addFnAttr(llvm::Attribute::NullPointerIsValid);
        if (record.flags & kManaged) function->setGC(kGcName);
    }
    if (record.flags & kNoSafepoint) function->addFnAttr(kLeafName);
    bool imported = available || record.blockStarts.empty() && record.flags & kManaged;
    if (imported) function->setDSOLocal(true);
    else if (record.blockStarts.empty() && !module_->getTargetTriple().isOSWindows()) extendArguments(*function);
    if (record.flags & kShared) function->addFnAttr(kSharedName);
    if (record.flags & kBackward) function->addFnAttr(kBackwardName);
    if (record.flags & kForeign) function->addFnAttr(kForeignName);
    else {
        placeInProgram(*function);
        function->addFnAttr(kOwnName);
    }
    if (record.flags & kContext) {
        function->addFnAttr(kContextName);
        for (auto attribute : {llvm::Attribute::OptimizeNone, llvm::Attribute::Convergent, llvm::Attribute::NoMerge}) function->addFnAttr(attribute);
        function->addRetAttr(llvm::Attribute::NonNull);
    }
    if (record.flags & kAllocationFree) function->addFnAttr(kAllocationFreeName);
    if (record.flags & kCallback) function->addFnAttr(kCallbackName);
    if (record.flags & kCold) function->addFnAttr(llvm::Attribute::Cold);
    if (record.flags & kNoInline) function->addFnAttr(llvm::Attribute::NoInline);
    if (record.flags & kAlwaysInline) function->addFnAttr(llvm::Attribute::AlwaysInline);
    if (record.flags & kNoReturn) function->setDoesNotReturn();
    if (record.flags & kPure) {
        function->setDoesNotAccessMemory();
        function->setWillReturn();
        function->setDoesNotThrow();
    }
    if (!external) function->setUnnamedAddr(llvm::GlobalValue::UnnamedAddr::Global);
    functions_.push_back(function);
}

}
