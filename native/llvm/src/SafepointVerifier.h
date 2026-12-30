#pragma once

#include <string>

#include "llvm/IR/Module.h"

namespace sora {

bool isSafepoint(const llvm::Instruction& instruction);
bool survivesSafepoint(const llvm::Value* value);
bool isNarrow(const llvm::Type* type);
bool isNarrowTuple(const llvm::Value* value);
std::string verifySafepoints(llvm::Module& module);

}
