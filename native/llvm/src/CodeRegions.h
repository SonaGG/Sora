#pragma once

#include "llvm/ADT/SetVector.h"
#include "llvm/IR/Dominators.h"
#include "llvm/IR/Instructions.h"

namespace llvm {

class CodeExtractor;

}

namespace sora {

using Blocks = llvm::SmallSetVector<llvm::BasicBlock*, 8>;

bool isRealCall(const llvm::Instruction& instruction);
Blocks failingBlocks(llvm::Function& function, bool countsCaught = false);
unsigned callsIn(const Blocks& region);
Blocks regionFrom(llvm::BasicBlock* start, const llvm::DominatorTree& dominators, const llvm::BasicBlock* end = nullptr);
bool takesNarrowReferences(const llvm::CodeExtractor& extractor);

}
