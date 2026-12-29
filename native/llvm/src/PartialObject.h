#pragma once

#include "llvm/ADT/MapVector.h"
#include "llvm/ADT/SetVector.h"
#include "llvm/ADT/SmallPtrSet.h"
#include "llvm/Analysis/BlockFrequencyInfo.h"
#include "llvm/IR/Dominators.h"
#include "llvm/IR/IRBuilder.h"
#include "llvm/IR/InstrTypes.h"

namespace sora {

class PartialObject {
public:
    PartialObject(llvm::CallInst& allocation, const llvm::DominatorTree& dominators);

    bool isWorthDelaying(const llvm::BlockFrequencyInfo& frequencies);
    void delay(llvm::SmallVectorImpl<llvm::AllocaInst*>& slots);

private:
    enum class Kind { Access, Barrier, Comparison, Escape, Guarded, Query };

    struct Reference {
        llvm::Use* use;
        llvm::Instruction* place;
        int64_t offset;
        Kind kind;
    };

    struct Field {
        llvm::Type* type;
        llvm::MDNode* tag;
        bool isStored;
        llvm::Value* context = nullptr;
        llvm::AllocaInst* slot = nullptr;
    };

    bool collect();
    void add(llvm::Use& use, int64_t offset);
    Kind kindOf(llvm::Use& use, int64_t offset);
    void refine();
    bool comparesItself() const;
    bool areFieldsApart() const;
    void findLiveBlocks();
    bool findPoints();
    void findRealBlocks();
    void findEntries();
    bool advance();
    bool isReal(const llvm::Instruction& place) const;
    void create(llvm::Instruction& point);
    void rewrite(const Reference& reference);
    void answer(llvm::CallInst& query);
    void useReal(const Reference& reference);
    void useVirtual(const Reference& reference);
    llvm::Value* rebuild(llvm::IRBuilder<>& builder, llvm::Value* value);

    llvm::CallInst& allocation_;
    llvm::BasicBlock* origin_;
    const llvm::DataLayout& layout_;
    const llvm::DominatorTree& dominators_;
    bool isSplittable_ = true;
    llvm::SmallVector<llvm::Instruction*, 8> derived_;
    llvm::SmallVector<Reference, 16> references_;
    llvm::MapVector<int64_t, Field> fields_;
    llvm::SmallPtrSet<llvm::BasicBlock*, 16> live_;
    llvm::SmallPtrSet<llvm::BasicBlock*, 16> real_;
    llvm::SmallSetVector<llvm::Instruction*, 8> places_;
    llvm::DenseMap<llvm::BasicBlock*, llvm::Instruction*> escapes_;
    llvm::SmallSetVector<llvm::Instruction*, 4> points_;
    llvm::DenseMap<std::pair<llvm::BasicBlock*, llvm::Value*>, llvm::Value*> incoming_;
    llvm::AllocaInst* pointer_ = nullptr;
    llvm::SmallVector<llvm::CallInst*, 2> queries_;
};

}
