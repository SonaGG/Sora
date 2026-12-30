#pragma once

#include <memory>
#include <optional>
#include <unordered_map>
#include <vector>

#include "DebugBuilder.h"
#include "FunctionRecord.h"
#include "GlobalRecord.h"
#include "ReturnLayout.h"
#include "llvm/IR/Module.h"

namespace sora {

llvm::AttrBuilder passedByValue(llvm::LLVMContext& context, uint32_t size, uint32_t alignment);

class ModuleBuilder {
public:
    ModuleBuilder(llvm::LLVMContext& context, Reader& reader, bool debuggable);

    std::unique_ptr<llvm::Module> build(const llvm::Triple& triple, const llvm::DataLayout& layout);

    llvm::Type* type(Type type) const { return types_[static_cast<size_t>(type)]; }
    llvm::Function* function(uint32_t index) const { return functions_[index]; }
    const ReturnLayout& returnLayout(const llvm::Function& function) const { return returnLayouts_.at(&function); }
    llvm::GlobalVariable* global(uint32_t index) const { return globals_[index]; }
    llvm::Function* decode() const { return decode_; }
    llvm::Function* encode() const { return encode_; }
    llvm::GlobalVariable* thread();
    llvm::Function* personality();
    llvm::MDNode* aliasTag(uint32_t group);
    DebugBuilder* debug() { return debug_.get(); }

private:
    void declareIntrinsics();
    void declareGlobal(const GlobalRecord& record);
    void extendArguments(llvm::Function& function) const;
    void placeInProgram(llvm::GlobalValue& value) const;
    llvm::Type* globalType(const GlobalRecord& record);
    llvm::Constant* initializer(const GlobalRecord& record);
    void declare(const FunctionRecord& record);
    llvm::Function* declareConversion(const char* name, llvm::Type* result, llvm::Type* argument);

    llvm::LLVMContext& context_;
    Reader& reader_;
    bool debuggable_;
    std::unique_ptr<llvm::Module> module_;
    llvm::Type* types_[static_cast<size_t>(Type::Count)];
    std::unique_ptr<DebugBuilder> debug_;
    std::vector<FunctionRecord> records_;
    std::vector<llvm::Function*> functions_;
    std::unordered_map<const llvm::Function*, ReturnLayout> returnLayouts_;
    std::vector<llvm::GlobalVariable*> globals_;
    llvm::Function* decode_ = nullptr;
    llvm::Function* encode_ = nullptr;
    llvm::GlobalVariable* thread_ = nullptr;
    llvm::Function* personality_ = nullptr;
    llvm::MDNode* aliasRoot_ = nullptr;
    llvm::DenseMap<uint32_t, llvm::MDNode*> aliasTags_;
};

}
