#pragma once

#include <vector>

#include "ModuleBuilder.h"
#include "llvm/IR/IRBuilder.h"

namespace sora {

class FunctionBuilder {
public:
    FunctionBuilder(ModuleBuilder& module, const FunctionRecord& record, llvm::Function& function);

    void build();

private:
    llvm::Value* emit(uint32_t index);
    llvm::Value* emitBinary(uint32_t index);
    llvm::Value* emitConversion(uint32_t index);
    llvm::Value* emitConstant(uint32_t index);
    llvm::Value* emitLoad(uint32_t index);
    llvm::Value* emitStore(uint32_t index);
    llvm::Value* emitCall(uint32_t index);
    llvm::Value* emitAtomic(uint32_t index);
    llvm::CallBase* emitInvoke(uint32_t index, llvm::FunctionCallee callee, llvm::ArrayRef<llvm::Value*> arguments);
    llvm::Value* emitSwitch(uint32_t index);
    llvm::Value* emitPack(uint32_t index);
    llvm::Value* emitExtract(uint32_t index);
    llvm::Value* extendIndex(llvm::Value* index);
    llvm::BasicBlock* predecessor(uint32_t block, llvm::BasicBlock* target) const;
    void connectPhis();

    llvm::Value* first(uint32_t index) const { return values_[record_.first[index]]; }
    llvm::Value* second(uint32_t index) const { return values_[record_.second[index]]; }
    llvm::Value* third(uint32_t index) const { return values_[record_.third[index]]; }
    llvm::Type* typeOf(uint32_t index) const;

    ModuleBuilder& module_;
    const FunctionRecord& record_;
    llvm::Function& function_;
    llvm::IRBuilder<> builder_;
    std::vector<llvm::Value*> values_;
    std::vector<llvm::BasicBlock*> blocks_;
    std::vector<llvm::BasicBlock*> landings_;
    std::vector<uint32_t> phis_;
    uint32_t current_ = 0;
};

}
