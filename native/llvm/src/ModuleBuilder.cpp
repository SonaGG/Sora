#include "ModuleBuilder.h"

#include "FunctionBuilder.h"
#include "llvm/IR/Constants.h"

namespace sora {

namespace {

struct PendingRelocation {
    uint32_t global;
    uint32_t offset;
    uint32_t target;
};

llvm::Constant* initializer(llvm::LLVMContext& context, llvm::StringRef bytes, llvm::ArrayRef<PendingRelocation> relocations,
                            llvm::ArrayRef<llvm::GlobalVariable*> globals) {
    if (relocations.empty()) return llvm::ConstantDataArray::getString(context, bytes, false);
    llvm::SmallVector<llvm::Constant*> fields;
    uint32_t position = 0;
    for (const auto& relocation : relocations) {
        fields.push_back(llvm::ConstantDataArray::getString(context, bytes.slice(position, relocation.offset), false));
        fields.push_back(globals[relocation.target]);
        position = relocation.offset + 8;
    }
    fields.push_back(llvm::ConstantDataArray::getString(context, bytes.drop_front(position), false));
    return llvm::ConstantStruct::getAnon(context, fields, true);
}

}

ModuleBuilder::ModuleBuilder(llvm::LLVMContext& context, Reader& reader) : context_(context), reader_(reader) {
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
}

std::unique_ptr<llvm::Module> ModuleBuilder::build(const llvm::Triple& triple, const llvm::DataLayout& layout) {
    if (reader_.word() != kMagic || reader_.word() != kFormatVersion) return nullptr;
    module_ = std::make_unique<llvm::Module>(reader_.string(), context_);
    module_->setTargetTriple(triple);
    module_->setDataLayout(layout.getStringRepresentation() + "-ni:1");
    uint32_t globalCount = reader_.word();
    uint32_t functionCount = reader_.word();
    declareIntrinsics();
    readGlobals(globalCount);
    records_.reserve(functionCount);
    functions_.reserve(functionCount);
    for (uint32_t index = 0; index < functionCount && !reader_.failed(); ++index) {
        records_.push_back(FunctionRecord::read(reader_));
        if (!reader_.failed()) declare(records_.back());
    }
    if (reader_.failed()) return nullptr;
    for (uint32_t index = 0; index < functionCount; ++index) {
        if (!records_[index].blockStarts.empty()) FunctionBuilder(*this, records_[index], *functions_[index]).build();
    }
    return std::move(module_);
}

void ModuleBuilder::declareIntrinsics() {
    decode_ = declareConversion(kDecodeName, type(Type::Ref), type(Type::I32));
    encode_ = declareConversion(kEncodeName, type(Type::I32), type(Type::Ref));
}

llvm::Function* ModuleBuilder::declareConversion(const char* name, llvm::Type* result, llvm::Type* argument) {
    auto* signature = llvm::FunctionType::get(result, {argument}, false);
    auto* function = llvm::Function::Create(signature, llvm::GlobalValue::ExternalLinkage, name, *module_);
    function->setDoesNotAccessMemory();
    function->setDoesNotThrow();
    function->setWillReturn();
    function->addFnAttr("gc-leaf-function");
    return function;
}

llvm::GlobalVariable* ModuleBuilder::thread() {
    if (!thread_) {
        auto model = llvm::GlobalValue::LocalExecTLSModel;
        thread_ = new llvm::GlobalVariable(*module_, llvm::ArrayType::get(type(Type::I64), 8), false, llvm::GlobalValue::ExternalLinkage,
                                           nullptr, kThreadName, nullptr, model);
        thread_->setAlignment(llvm::Align(64));
    }
    return thread_;
}

void ModuleBuilder::readGlobals(uint32_t count) {
    std::vector<llvm::StringRef> contents;
    std::vector<llvm::SmallVector<PendingRelocation, 0>> relocations(count);
    for (uint32_t index = 0; index < count && !reader_.failed(); ++index) {
        auto name = reader_.string();
        uint32_t flags = reader_.word();
        uint32_t alignment = reader_.word();
        auto bytes = reader_.string();
        uint32_t relocationCount = reader_.word();
        for (uint32_t item = 0; item < relocationCount; ++item) {
            uint32_t offset = reader_.word();
            relocations[index].push_back({index, offset, reader_.word()});
        }
        auto linkage = flags & kExportedData ? llvm::GlobalValue::ExternalLinkage : llvm::GlobalValue::InternalLinkage;
        llvm::Type* valueType;
        if (relocations[index].empty()) {
            valueType = llvm::ArrayType::get(type(Type::I8), bytes.size());
        } else {
            llvm::SmallVector<llvm::Type*> fields;
            uint32_t position = 0;
            for (const auto& relocation : relocations[index]) {
                fields.push_back(llvm::ArrayType::get(type(Type::I8), relocation.offset - position));
                fields.push_back(type(Type::Ptr));
                position = relocation.offset + 8;
            }
            fields.push_back(llvm::ArrayType::get(type(Type::I8), bytes.size() - position));
            valueType = llvm::StructType::get(context_, fields, true);
        }
        auto* global = new llvm::GlobalVariable(*module_, valueType, flags & kConstantData, linkage, nullptr, name);
        global->setAlignment(llvm::Align(alignment));
        if (!(flags & kExportedData)) global->setUnnamedAddr(llvm::GlobalValue::UnnamedAddr::Global);
        contents.push_back(bytes);
        globals_.push_back(global);
    }
    if (reader_.failed()) return;
    for (uint32_t index = 0; index < count; ++index) {
        globals_[index]->setInitializer(initializer(context_, contents[index], relocations[index], globals_));
    }
}

void ModuleBuilder::declare(const FunctionRecord& record) {
    llvm::SmallVector<llvm::Type*, 8> parameters;
    for (uint32_t parameter : record.parameterTypes) parameters.push_back(types_[parameter]);
    auto* signature = llvm::FunctionType::get(type(record.returnType), parameters, false);
    bool external = record.blockStarts.empty() || record.flags & kExported;
    auto linkage = external ? llvm::GlobalValue::ExternalLinkage : llvm::GlobalValue::InternalLinkage;
    auto* function = llvm::Function::Create(signature, linkage, record.name, *module_);
    if (!record.blockStarts.empty() && record.flags & kManaged) function->setGC(kGcName);
    if (record.flags & kNoSafepoint) function->addFnAttr("gc-leaf-function");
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
