#include "GlobalChecks.h"

#include "llvm/IR/Constants.h"
#include "llvm/IR/InstIterator.h"
#include "llvm/IR/Instructions.h"

namespace sora {

namespace {

bool isPresent(const llvm::Value* value) {
    auto* object = llvm::dyn_cast<llvm::GlobalObject>(value->stripPointerCasts());
    return object && !object->hasExternalWeakLinkage();
}

bool comparesPresent(const llvm::ICmpInst& comparison) {
    if (!comparison.isEquality()) return false;
    auto* left = comparison.getOperand(0);
    auto* right = comparison.getOperand(1);
    return (llvm::isa<llvm::ConstantPointerNull>(right) && isPresent(left)) || (llvm::isa<llvm::ConstantPointerNull>(left) && isPresent(right));
}

}

void foldGlobalChecks(llvm::Module& module) {
    for (auto& function : module) {
        for (auto& instruction : llvm::make_early_inc_range(llvm::instructions(function))) {
            auto* comparison = llvm::dyn_cast<llvm::ICmpInst>(&instruction);
            if (!comparison || !comparesPresent(*comparison)) continue;
            comparison->replaceAllUsesWith(llvm::ConstantInt::getBool(comparison->getType(), comparison->getPredicate() == llvm::ICmpInst::ICMP_NE));
            comparison->eraseFromParent();
        }
    }
}

}
