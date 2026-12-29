#pragma once

#include "llvm/ADT/SmallVector.h"
#include "llvm/IR/Instruction.h"

namespace sora {

bool mayCollectAt(llvm::Instruction& point, const llvm::Value* created = nullptr);
llvm::SmallVector<llvm::Instruction*, 2> boundariesBefore(llvm::Instruction& point);

}
