#include "Conversions.h"
#include "Format.h"
#include "llvm/IR/IRBuilder.h"
#include "llvm/IR/InstrTypes.h"
#include "llvm/IR/Module.h"

namespace flint {

namespace {

llvm::BasicBlock::iterator insertionPointAfter(llvm::Value* value, llvm::Function& function) {
    if (auto* instruction = llvm::dyn_cast<llvm::Instruction>(value)) return *instruction->getInsertionPointAfterDef();
    return function.getEntryBlock().getFirstInsertionPt();
}

void placeDecodes(llvm::Function& function, llvm::Function& decode) {
    for (auto* user : llvm::make_early_inc_range(decode.users())) {
        auto* call = llvm::cast<llvm::CallInst>(user);
        if (call->getFunction() == &function) {
            call->moveBefore(insertionPointAfter(call->getArgOperand(0), function));
        }
    }
}

void placeEncodes(llvm::Function& function, llvm::Function& encode) {
    for (auto* user : llvm::make_early_inc_range(encode.users())) {
        auto* call = llvm::cast<llvm::CallInst>(user);
        if (call->getFunction() != &function) continue;
        for (auto& use : llvm::make_early_inc_range(call->uses())) {
            auto* consumer = llvm::cast<llvm::Instruction>(use.getUser());
            auto* phi = llvm::dyn_cast<llvm::PHINode>(consumer);
            auto* anchor = phi ? phi->getIncomingBlock(use)->getTerminator() : consumer;
            auto* copy = call->clone();
            copy->insertBefore(anchor->getIterator());
            use.set(copy);
        }
        call->eraseFromParent();
    }
}

}

llvm::PreservedAnalyses ConversionPlacementPass::run(llvm::Function& function, llvm::FunctionAnalysisManager&) {
    auto* module = function.getParent();
    if (auto* decode = module->getFunction(kDecodeName)) placeDecodes(function, *decode);
    if (auto* encode = module->getFunction(kEncodeName)) placeEncodes(function, *encode);
    llvm::PreservedAnalyses preserved;
    preserved.preserveSet<llvm::CFGAnalyses>();
    return preserved;
}

}
