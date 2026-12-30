#pragma once

#include "ThreadState.h"
#include "llvm/IR/InstrTypes.h"

namespace sora {

class OwnedAllocations {
public:
    explicit OwnedAllocations(llvm::Module& module);

    void allocate(llvm::CallInst& call);
    void reclaim(llvm::CallInst& call);

private:
    static constexpr uint64_t kLargestInline = 512;
    static constexpr unsigned kCellBits = 4;

    llvm::Value* slot(llvm::IRBuilder<>& builder, uint64_t size) { return state_.ownedCells(builder, static_cast<unsigned>((size - 1) >> kCellBits)); }
    llvm::Value* take(llvm::IRBuilder<>& builder, llvm::CallInst& call, llvm::Value* slot, llvm::Value* cells, uint64_t size);

    ThreadState state_;
    uint64_t base_;
};

}
