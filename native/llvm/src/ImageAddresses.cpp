#include "ImageAddresses.h"

#include "llvm/ADT/DenseMap.h"
#include "llvm/IR/Constants.h"
#include "llvm/IR/Operator.h"
#include "llvm/Transforms/Utils/ModuleUtils.h"

namespace sora {

namespace {

constexpr uint64_t kLowBase = uint64_t{1} << 32;
constexpr uint64_t kHighBase = uint64_t{1} << 40;
constexpr char kProgramHeader[] = "_mh_execute_header";
constexpr char kLibraryHeader[] = "_mh_dylib_header";
constexpr char kAddresses[] = "image_addresses";
constexpr char kSection[] = "__DATA,__addresses,regular,live_support";

constexpr char kSharedSection[] = "sora_addresses";
constexpr char kIndirect[] = "indirect_address";
constexpr uint64_t kIndirectMark = 1;

bool isRelocated(const llvm::Module& module) { return module.getTargetTriple().isOSBinFormatMachO(); }

bool usesHeader(const llvm::Module& module) { return isRelocated(module) && module.getTargetTriple().isAArch64(); }

bool needsDefinitions(const llvm::Module& module) { return isRelocated(module) && !usesHeader(module); }

class AddressRewriter {
public:
    AddressRewriter(llvm::Module& module, bool shared)
        : module_(module), header_(shared ? kLibraryHeader : kProgramHeader), layout_(module.getDataLayout()), short_(llvm::Type::getInt32Ty(module.getContext())),
          long_(llvm::Type::getInt64Ty(module.getContext())) {}

    void run() {
        llvm::SmallVector<llvm::GlobalVariable*> globals;
        for (auto& global : module_.globals()) {
            if (global.hasInitializer() && !global.hasAvailableExternallyLinkage()) globals.push_back(&global);
        }
        for (auto* global : globals) rewrite(*global);
        if (!tables_.empty()) llvm::appendToCompilerUsed(module_, tables_);
    }

private:
    void rewrite(llvm::GlobalVariable& global) {
        positions_.clear();
        global_ = &global;
        auto* contents = rewrite(global.getInitializer(), 0);
        if (positions_.empty()) return;
        global.setInitializer(contents);
        global.setConstant(false);
        if (global.hasPrivateLinkage()) global.setLinkage(llvm::GlobalValue::InternalLinkage);
        record(global);
    }

    llvm::Constant* rewrite(llvm::Constant* value, uint64_t position) {
        if (auto* address = addressOf(value)) {
            auto* missing = needsDefinitions(module_) ? undefined(address) : nullptr;
            positions_.push_back({position, missing != nullptr});
            if (missing) address = llvm::ConstantExpr::getPtrToInt(indirection(missing), long_);
            return difference(address, usesHeader(module_) ? header() : at(*global_, position));
        }
        if (!llvm::isa<llvm::ConstantStruct, llvm::ConstantArray>(value)) return value;
        auto* structure = llvm::dyn_cast<llvm::StructType>(value->getType());
        llvm::SmallVector<llvm::Constant*> elements;
        for (unsigned index = 0; index < value->getNumOperands(); ++index) {
            auto* element = llvm::cast<llvm::Constant>(value->getOperand(index));
            uint64_t offset = structure ? layout_.getStructLayout(structure)->getElementOffset(index).getFixedValue()
                                        : index * layout_.getTypeAllocSize(element->getType()).getFixedValue();
            elements.push_back(rewrite(element, position + offset));
        }
        if (structure) return llvm::ConstantStruct::get(structure, elements);
        return llvm::ConstantArray::get(llvm::cast<llvm::ArrayType>(value->getType()), elements);
    }

    llvm::Constant* addressOf(llvm::Constant* value) {
        auto* expression = llvm::dyn_cast<llvm::ConstantExpr>(value);
        if (!expression || value->getType() != short_) return nullptr;
        if (auto* conversion = llvm::dyn_cast<llvm::PtrToIntOperator>(expression)) {
            return llvm::ConstantExpr::getPtrToInt(llvm::cast<llvm::Constant>(conversion->getPointerOperand()), long_);
        }
        if (expression->getOpcode() != llvm::Instruction::Trunc) return nullptr;
        auto* wide = expression->getOperand(0);
        auto* sum = llvm::dyn_cast<llvm::ConstantExpr>(wide);
        auto* base = sum && sum->getOpcode() == llvm::Instruction::Add ? sum->getOperand(0) : wide;
        return llvm::isa<llvm::PtrToIntOperator>(base) ? wide : nullptr;
    }

    llvm::Constant* undefined(llvm::Constant* address) {
        auto* conversion = llvm::dyn_cast<llvm::PtrToIntOperator>(address);
        auto* addend = conversion ? nullptr : llvm::cast<llvm::Constant>(address->getOperand(1));
        if (!conversion) conversion = llvm::cast<llvm::PtrToIntOperator>(address->getOperand(0));
        auto* pointer = llvm::cast<llvm::Constant>(conversion->getPointerOperand());
        llvm::APInt offset(layout_.getIndexTypeSizeInBits(pointer->getType()), 0);
        auto* target = llvm::dyn_cast<llvm::GlobalValue>(pointer->stripAndAccumulateConstantOffsets(layout_, offset, true));
        if (!target || !target->isDeclarationForLinker()) return nullptr;
        return addend ? llvm::ConstantExpr::getGetElementPtr(llvm::Type::getInt8Ty(module_.getContext()), pointer, addend) : pointer;
    }

    llvm::Constant* indirection(llvm::Constant* target) {
        auto& slot = indirections_[target];
        if (slot) return slot;
        slot = new llvm::GlobalVariable(module_, target->getType(), true, llvm::GlobalValue::PrivateLinkage, target, kIndirect);
        slot->setUnnamedAddr(llvm::GlobalValue::UnnamedAddr::Global);
        return slot;
    }

    llvm::Constant* difference(llvm::Constant* address, llvm::Constant* origin) {
        auto* base = llvm::ConstantExpr::getPtrToInt(origin, long_);
        return llvm::ConstantExpr::getTrunc(llvm::ConstantExpr::getSub(address, base), short_);
    }

    llvm::Constant* header() {
        if (auto* existing = module_.getNamedGlobal(header_)) return existing;
        auto* header = new llvm::GlobalVariable(module_, llvm::Type::getInt8Ty(module_.getContext()), true, llvm::GlobalValue::ExternalLinkage,
                                                nullptr, header_);
        header->setDSOLocal(true);
        return header;
    }

    llvm::Constant* at(llvm::GlobalVariable& global, uint64_t offset) {
        auto* bytes = llvm::Type::getInt8Ty(module_.getContext());
        return llvm::ConstantExpr::getGetElementPtr(bytes, &global, llvm::ConstantInt::get(long_, offset));
    }

    void record(llvm::GlobalVariable& global) {
        auto* type = llvm::ArrayType::get(short_, positions_.size());
        auto* table = new llvm::GlobalVariable(module_, type, false, llvm::GlobalValue::InternalLinkage, nullptr, kAddresses);
        llvm::SmallVector<llvm::Constant*> entries;
        for (auto [position, isIndirect] : positions_) {
            auto* target = llvm::ConstantExpr::getPtrToInt(at(global, position + (isIndirect ? kIndirectMark : 0)), long_);
            entries.push_back(difference(target, at(*table, entries.size() * 4)));
        }
        table->setInitializer(llvm::ConstantArray::get(type, entries));
        table->setSection(isRelocated(module_) ? kSection : kSharedSection);
        if (!isRelocated(module_)) table->setMetadata(llvm::LLVMContext::MD_associated, llvm::MDNode::get(module_.getContext(), llvm::ValueAsMetadata::get(&global)));
        tables_.push_back(table);
        table->setAlignment(llvm::Align(4));
    }

    llvm::Module& module_;
    const char* header_;
    const llvm::DataLayout& layout_;
    llvm::Type* short_;
    llvm::Type* long_;
    llvm::GlobalVariable* global_ = nullptr;
    llvm::SmallVector<std::pair<uint64_t, bool>> positions_;
    llvm::SmallVector<llvm::GlobalValue*> tables_;
    llvm::DenseMap<llvm::Constant*, llvm::GlobalVariable*> indirections_;
};

}

llvm::Value* pointerInImage(llvm::IRBuilderBase& builder, llvm::Value* address, llvm::Type* type) {
    auto* wide = builder.CreateZExt(address, builder.getInt64Ty());
    auto& module = *builder.GetInsertBlock()->getModule();
    if (!address->getType()->isIntegerTy(32) || !isRelocated(module)) return builder.CreateIntToPtr(wide, type);
    return builder.CreateIntToPtr(builder.CreateOr(wide, usesHeader(module) ? kHighBase : kLowBase), type);
}

uint64_t referenceBase(const llvm::Module& module) { return usesHeader(module) ? kHighBase : 0; }

llvm::Value* typeWord(llvm::IRBuilderBase& builder, llvm::Value* type) {
    auto* address = builder.CreatePtrToInt(type, builder.getInt64Ty());
    if (!isRelocated(*builder.GetInsertBlock()->getModule())) return address;
    return builder.CreateAnd(address, UINT32_MAX);
}

void relocateImageAddresses(llvm::Module& module, bool shared) {
    if (isRelocated(module) || (shared && module.getTargetTriple().isOSBinFormatELF())) AddressRewriter(module, shared).run();
}

}
