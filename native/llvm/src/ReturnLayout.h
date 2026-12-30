#pragma once

#include "llvm/ADT/SmallVector.h"
#include "llvm/IR/DerivedTypes.h"
#include "llvm/IR/IRBuilder.h"

namespace sora {

class ReturnLayout {
public:
    ReturnLayout(llvm::LLVMContext& context, llvm::ArrayRef<llvm::Type*> parts, bool hasFewRegisters);

    llvm::StructType* type() const { return type_; }
    llvm::Value* pack(llvm::IRBuilder<>& builder, llvm::ArrayRef<llvm::Value*> parts) const;
    llvm::Value* extract(llvm::IRBuilder<>& builder, llvm::Value* tuple, unsigned index) const;

private:
    struct Place {
        unsigned word;
        unsigned position;
    };

    struct Word {
        llvm::Type* type;
        unsigned filled;
        unsigned count;
    };

    void placeAlone(llvm::Type* part);
    void placeInVector(llvm::Type* part);
    void placeInInteger(llvm::Type* part);
    void append(llvm::Type* part, unsigned filled);
    unsigned openWord(llvm::Type* part, bool isInteger) const;

    llvm::SmallVector<llvm::Type*, 8> parts_;
    llvm::SmallVector<Place, 8> places_;
    llvm::SmallVector<Word, 4> words_;
    llvm::StructType* type_ = nullptr;
};

}
