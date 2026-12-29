#pragma once

#include "llvm/IR/Dominators.h"
#include "llvm/IR/InstrTypes.h"
#include "llvm/IR/Module.h"

namespace sora {

bool isGuarded(const llvm::Use& use, llvm::ArrayRef<llvm::CallInst*> queries, const llvm::DominatorTree& dominators);
bool separateChoices(llvm::Function& function);
bool confirmEscapes(llvm::Function& function);
void confirmEscapes(llvm::Module& module);

}
