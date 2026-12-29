#include "ImageAddresses.h"

#include "llvm/IR/Constants.h"
#include "llvm/IR/Operator.h"
#include "llvm/Transforms/Utils/ModuleUtils.h"

namespace sora {

namespace {

constexpr uint64_t kImageBase = uint64_t{1} << 32;
constexpr char kHeader[] = "_mh_execute_header";
constexpr char kAddresses[] = "image_addresses";
constexpr char kSection[] = "__DATA,__addresses,regular,live_support";

constexpr char kSharedSection[] = "sora_addresses";

bool isRelocated(const llvm::Module& module) { return module.getTargetTriple().isOSBinFormatMachO(); }

class AddressRewriter {
public:
    explicit AddressRewriter(llvm::Module& module)
        : module_(module), layout_(module.getDataLayout()), short_(llvm::Type::getInt32Ty(module.getContext())),
          long_(llvm::Type::getInt64Ty(module.getContext())) {}

    void run() {
        llvm::SmallVector<llvm::GlobalVariable*> globals;
        for (auto& global : module_.globals()) {
            if (global.hasInitializer() && !global.hasAvailableExternallyLinkage()) globals.push_back(&global);
        }
        for (auto* global : globals) rewrite(*global);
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
            positions_.push_back(position);
            return difference(address, isRelocated(module_) ? header() : at(*global_, position));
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

    llvm::Constant* difference(llvm::Constant* address, llvm::Constant* origin) {
        auto* base = llvm::ConstantExpr::getPtrToInt(origin, long_);
        return llvm::ConstantExpr::getTrunc(llvm::ConstantExpr::getSub(address, base), short_);
    }

    llvm::Constant* header() {
        if (auto* existing = module_.getNamedGlobal(kHeader)) return existing;
        auto* header = new llvm::GlobalVariable(module_, llvm::Type::getInt8Ty(module_.getContext()), true, llvm::GlobalValue::ExternalLinkage,
                                                nullptr, kHeader);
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
        for (auto position : positions_) {
            auto* target = llvm::ConstantExpr::getPtrToInt(at(global, position), long_);
            entries.push_back(difference(target, at(*table, entries.size() * 4)));
        }
        table->setInitializer(llvm::ConstantArray::get(type, entries));
        table->setSection(isRelocated(module_) ? kSection : kSharedSection);
        if (!isRelocated(module_)) table->setMetadata(llvm::LLVMContext::MD_associated, llvm::MDNode::get(module_.getContext(), llvm::ValueAsMetadata::get(&global)));
        llvm::appendToCompilerUsed(module_, {table});
        table->setAlignment(llvm::Align(4));
    }

    llvm::Module& module_;
    const llvm::DataLayout& layout_;
    llvm::Type* short_;
    llvm::Type* long_;
    llvm::GlobalVariable* global_ = nullptr;
    llvm::SmallVector<uint64_t> positions_;
};

}

llvm::Value* pointerInImage(llvm::IRBuilderBase& builder, llvm::Value* address, llvm::Type* type) {
    auto* wide = builder.CreateZExt(address, builder.getInt64Ty());
    bool isShort = address->getType()->isIntegerTy(32) && isRelocated(*builder.GetInsertBlock()->getModule());
    return builder.CreateIntToPtr(isShort ? builder.CreateOr(wide, kImageBase) : wide, type);
}

llvm::Value* typeWord(llvm::IRBuilderBase& builder, llvm::Value* type) {
    if (!isRelocated(*builder.GetInsertBlock()->getModule())) return builder.CreatePtrToInt(type, builder.getInt64Ty());
    return builder.CreateZExt(builder.CreatePtrToInt(type, builder.getInt32Ty()), builder.getInt64Ty());
}

void relocateImageAddresses(llvm::Module& module, bool shared) {
    if (isRelocated(module) || (shared && module.getTargetTriple().isOSBinFormatELF())) AddressRewriter(module).run();
}

}
