#include "Conversions.h"
#include "Format.h"
#include "ImageAddresses.h"
#include "llvm/IR/IRBuilder.h"
#include "llvm/IR/Module.h"

namespace sora {

namespace {

template <typename Lower>
void replaceCalls(llvm::Module& module, const char* name, Lower lower) {
    auto* function = module.getFunction(name);
    if (!function) return;
    for (auto* user : llvm::make_early_inc_range(function->users())) {
        auto* call = llvm::cast<llvm::CallInst>(user);
        llvm::IRBuilder<> builder(call);
        call->replaceAllUsesWith(lower(builder, call->getArgOperand(0), call->getType()));
        call->eraseFromParent();
    }
    function->eraseFromParent();
}

}

llvm::PreservedAnalyses ConversionLoweringPass::run(llvm::Module& module, llvm::ModuleAnalysisManager&) {
    auto base = referenceBase(module);
    replaceCalls(module, kDecodeName, [this, base](llvm::IRBuilder<>& builder, llvm::Value* value, llvm::Type* type) -> llvm::Value* {
        auto* wide = builder.CreateZExt(builder.CreatePtrToInt(value, builder.getInt32Ty()), builder.getInt64Ty());
        auto* address = builder.CreateShl(wide, shift_, "", true, true);
        if (!base) return builder.CreateIntToPtr(address, type);
        auto* reference = builder.CreateIntToPtr(builder.CreateOr(address, base), type);
        auto* empty = llvm::ConstantPointerNull::get(llvm::cast<llvm::PointerType>(type));
        return builder.CreateSelect(builder.CreateIsNull(value), empty, reference);
    });
    replaceCalls(module, kEncodeName, [this](llvm::IRBuilder<>& builder, llvm::Value* value, llvm::Type* type) {
        auto* address = builder.CreatePtrToInt(value, builder.getInt64Ty());
        return builder.CreateIntToPtr(builder.CreateTrunc(builder.CreateLShr(address, shift_), builder.getInt32Ty()), type);
    });
    return llvm::PreservedAnalyses::none();
}

}
