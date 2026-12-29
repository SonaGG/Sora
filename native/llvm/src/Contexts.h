#pragma once

#include "llvm/IR/Function.h"
#include "llvm/IR/IRBuilder.h"

namespace sora {

bool isContext(const llvm::Value& value);
llvm::Value* copyContext(llvm::IRBuilder<>& builder, const llvm::Value& context);
bool forwardContexts(llvm::Function& function);

}
