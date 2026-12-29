#pragma once

#include "llvm/ADT/SmallVector.h"
#include "llvm/IR/Instruction.h"

namespace sora {

llvm::SmallVector<llvm::Instruction*, 2> openBarriers(llvm::Instruction& point, llvm::ArrayRef<llvm::Instruction*> ownAddresses = {});

}
