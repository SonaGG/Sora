#include "CachedBoxes.h"

#include "llvm/IR/IRBuilder.h"
#include "llvm/IR/InstIterator.h"
#include "llvm/IR/PatternMatch.h"

namespace sora {

namespace {

using namespace llvm::PatternMatch;

constexpr llvm::StringLiteral kTables = "boxes:";
constexpr int64_t kValueOffset = 8;
constexpr uint64_t kBoxShift = 4;
constexpr int64_t kSmallest = -128;

struct CachedBox {
    llvm::GlobalVariable* table;
    llvm::Value* offset = nullptr;
};

std::optional<CachedBox> cachedBox(llvm::Value* pointer) {
    llvm::Value* address = nullptr;
    llvm::Value* offset = nullptr;
    if (!match(pointer, m_IntToPtr(m_c_Add(m_PtrToInt(m_Value(address)), m_Value(offset))))) return std::nullopt;
    auto* table = llvm::dyn_cast<llvm::GlobalVariable>(address->stripPointerCasts());
    return table && table->getName().starts_with(kTables) ? std::optional(CachedBox{table, offset}) : std::nullopt;
}

int64_t smallestIn(const llvm::GlobalVariable& table) {
    auto kind = table.getName().drop_front(kTables.size());
    return kind.starts_with("Char") || kind.starts_with("Boolean") ? 0 : kSmallest;
}

llvm::Value* valueOf(llvm::IRBuilder<>& builder, const CachedBox& box, llvm::Type* type) {
    llvm::Value* index = nullptr;
    llvm::Value* narrow = nullptr;
    llvm::Value* source = nullptr;
    if (!match(box.offset, m_Shl(m_Value(index), m_SpecificInt(kBoxShift)))) index = builder.CreateLShr(box.offset, kBoxShift);
    if (match(index, m_ZExt(m_Value(narrow)))) index = narrow;
    auto smallest = smallestIn(*box.table);
    if (index->getType() == type && match(index, m_Add(m_Value(source), m_SpecificInt(llvm::APInt(type->getIntegerBitWidth(), -smallest))))) return source;
    index = builder.CreateZExtOrTrunc(index, type);
    return builder.CreateAdd(index, llvm::ConstantInt::getSigned(type, smallest));
}

llvm::Value* readValue(llvm::LoadInst& load) {
    if (!load.isSimple() || !load.getType()->isIntegerTy()) return nullptr;
    llvm::APInt distance(64, 0);
    auto* pointer = load.getPointerOperand()->stripAndAccumulateConstantOffsets(load.getDataLayout(), distance, true);
    auto box = distance == kValueOffset ? cachedBox(pointer) : std::nullopt;
    llvm::IRBuilder<> builder(&load);
    return box ? valueOf(builder, *box, load.getType()) : nullptr;
}

llvm::Value* compareToNull(llvm::ICmpInst& comparison) {
    if (!comparison.isEquality() || !llvm::isa<llvm::ConstantPointerNull>(comparison.getOperand(1)) || !cachedBox(comparison.getOperand(0))) return nullptr;
    return llvm::ConstantInt::getBool(comparison.getType(), comparison.getPredicate() == llvm::CmpInst::ICMP_NE);
}

}

bool readCachedBoxes(llvm::Function& function) {
    bool isChanged = false;
    for (auto& instruction : llvm::make_early_inc_range(llvm::instructions(function))) {
        llvm::Value* value = nullptr;
        if (auto* load = llvm::dyn_cast<llvm::LoadInst>(&instruction)) value = readValue(*load);
        else if (auto* comparison = llvm::dyn_cast<llvm::ICmpInst>(&instruction)) value = compareToNull(*comparison);
        if (!value) continue;
        instruction.replaceAllUsesWith(value);
        instruction.eraseFromParent();
        isChanged = true;
    }
    return isChanged;
}

}
