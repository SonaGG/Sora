#pragma once

#include "llvm/ADT/STLFunctionalExtras.h"
#include "llvm/ADT/SmallPtrSet.h"
#include "llvm/IR/Function.h"

namespace sora {

class AllocationChecks {
public:
    explicit AllocationChecks(llvm::Function& function);

    void add(llvm::BasicBlock* block) { blocks_.insert(block); }

    bool cover(llvm::BasicBlock* start, llvm::function_ref<bool(llvm::BasicBlock*)> isEnd,
               llvm::function_ref<bool(llvm::BasicBlock*)> isInside) const;

private:
    llvm::SmallPtrSet<llvm::BasicBlock*, 8> blocks_;
};

}
