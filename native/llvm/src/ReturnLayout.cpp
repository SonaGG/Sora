#include "ReturnLayout.h"

namespace sora {

namespace {

constexpr unsigned kWordBits = 64;
constexpr unsigned kVectorBits = 128;
constexpr unsigned kPlainRegisters = 8;

unsigned sizeOf(llvm::Type* type) { return std::max(type->getPrimitiveSizeInBits().getFixedValue(), uint64_t{8}); }

unsigned lanesOf(llvm::Type* type) { return kVectorBits / sizeOf(type); }

bool overflows(llvm::ArrayRef<llvm::Type*> parts) {
    unsigned floating = llvm::count_if(parts, [](llvm::Type* part) { return part->isFloatingPointTy(); });
    return floating > kPlainRegisters || parts.size() - floating > kPlainRegisters;
}

}

ReturnLayout::ReturnLayout(llvm::LLVMContext& context, llvm::ArrayRef<llvm::Type*> parts, bool hasFewRegisters) : parts_(parts) {
    bool isDense = hasFewRegisters || overflows(parts);
    for (auto* part : parts) {
        if (!isDense || part->isPointerTy()) placeAlone(part);
        else if (part->isFloatingPointTy()) placeInVector(part);
        else placeInInteger(part);
    }
    llvm::SmallVector<llvm::Type*, 4> types;
    for (auto& word : words_) {
        if (isDense && word.type->isFloatingPointTy()) word.type = llvm::FixedVectorType::get(word.type, lanesOf(word.type));
        else if (word.count > 1) word.type = llvm::Type::getInt64Ty(context);
        types.push_back(word.type);
    }
    type_ = llvm::StructType::get(context, types);
}

void ReturnLayout::placeAlone(llvm::Type* part) { append(part, kWordBits); }

void ReturnLayout::placeInVector(llvm::Type* part) {
    unsigned index = openWord(part, false);
    if (index == words_.size()) return append(part, 1);
    places_.push_back({index, words_[index].filled++});
}

void ReturnLayout::placeInInteger(llvm::Type* part) {
    unsigned index = openWord(part, true);
    unsigned size = sizeOf(part);
    if (index == words_.size()) return append(part, size);
    auto& word = words_[index];
    unsigned position = llvm::alignTo(word.filled, size);
    places_.push_back({index, position});
    word.filled = position + size;
    ++word.count;
}

void ReturnLayout::append(llvm::Type* part, unsigned filled) {
    places_.push_back({static_cast<unsigned>(words_.size()), 0});
    words_.push_back({part, filled, 1});
}

unsigned ReturnLayout::openWord(llvm::Type* part, bool isInteger) const {
    for (unsigned index = 0; index < words_.size(); ++index) {
        const auto& word = words_[index];
        if (word.type->isPointerTy() || word.type->isIntegerTy() != isInteger) continue;
        if (isInteger ? llvm::alignTo(word.filled, sizeOf(part)) + sizeOf(part) <= kWordBits : word.type == part && word.filled < lanesOf(part)) return index;
    }
    return words_.size();
}

llvm::Value* ReturnLayout::pack(llvm::IRBuilder<>& builder, llvm::ArrayRef<llvm::Value*> parts) const {
    llvm::SmallVector<llvm::Value*, 4> words(words_.size());
    for (unsigned index = 0; index < parts.size(); ++index) {
        auto [word, position] = places_[index];
        auto* type = words_[word].type;
        auto*& value = words[word];
        if (type->isVectorTy()) {
            if (!value) value = llvm::PoisonValue::get(type);
            value = builder.CreateInsertElement(value, parts[index], uint64_t{position});
        } else if (words_[word].count > 1) {
            auto* shifted = builder.CreateShl(builder.CreateZExt(parts[index], type), position);
            value = value ? builder.CreateOr(value, shifted) : shifted;
        } else {
            value = parts[index];
        }
    }
    llvm::Value* result = llvm::PoisonValue::get(type_);
    for (unsigned word = 0; word < words.size(); ++word) result = builder.CreateInsertValue(result, words[word], word);
    return result;
}

llvm::Value* ReturnLayout::extract(llvm::IRBuilder<>& builder, llvm::Value* tuple, unsigned index) const {
    auto [word, position] = places_[index];
    auto* value = builder.CreateExtractValue(tuple, word);
    if (words_[word].type->isVectorTy()) return builder.CreateExtractElement(value, uint64_t{position});
    return words_[word].count > 1 ? builder.CreateTrunc(builder.CreateLShr(value, position), parts_[index]) : value;
}

}
