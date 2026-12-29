#pragma once

#include "llvm/IR/IRBuilder.h"
#include "llvm/IR/Module.h"

namespace sora {

llvm::Value* pointerInImage(llvm::IRBuilderBase& builder, llvm::Value* address, llvm::Type* type);
llvm::Value* typeWord(llvm::IRBuilderBase& builder, llvm::Value* type);
void relocateImageAddresses(llvm::Module& module, bool shared);

}
