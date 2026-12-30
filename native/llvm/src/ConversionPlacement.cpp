#include "Allocations.h"
#include "Conversions.h"
#include "Format.h"
#include "ReferenceWidening.h"
#include "SafepointVerifier.h"
#include "TupleSplitting.h"
#include "llvm/IR/IRBuilder.h"
#include "llvm/IR/InstIterator.h"
#include "llvm/IR/InstrTypes.h"
#include "llvm/IR/Module.h"

namespace sora {

namespace {

llvm::CallInst* convert(llvm::Module& module, const char* name, llvm::Type* result, llvm::Value* value, llvm::BasicBlock::iterator position) {
    auto conversion = module.getOrInsertFunction(name, result, value->getType());
    llvm::cast<llvm::Function>(conversion.getCallee())->addFnAttr(kLeafName);
    return llvm::CallInst::Create(conversion, value, "", position);
}

void track(llvm::Value& narrow, llvm::Function& function) {
    auto& module = *function.getParent();
    auto* wide = convert(module, kDecodeName, llvm::PointerType::get(module.getContext(), kManagedAddressSpace), &narrow, insertionPointAfter(&narrow, function));
    auto* copy = convert(module, kEncodeName, narrow.getType(), wide, std::next(wide->getIterator()));
    narrow.replaceUsesWithIf(copy, [](llvm::Use& use) { return !isCallTo(*use.getUser(), kDecodeName); });
}

void trackReferences(llvm::Function& function) {
    llvm::SmallVector<llvm::Value*, 8> lost;
    auto add = [&](llvm::Value& value) {
        if (isNarrow(value.getType()) && !isCallTo(value, kEncodeName) && survivesSafepoint(&value)) lost.push_back(&value);
    };
    for (auto& argument : function.args()) add(argument);
    for (auto& instruction : llvm::instructions(function)) add(instruction);
    for (auto* narrow : lost) track(*narrow, function);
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
    bool isSplit = TupleSplitting(function).run();
    trackReferences(function);
    auto* module = function.getParent();
    auto* decode = module->getFunction(kDecodeName);
    auto* encode = module->getFunction(kEncodeName);
    ReferenceWidening(function, decode, encode).run();
    if (decode) placeDecodes(function, *decode);
    if (encode) placeEncodes(function, *encode);
    if (isSplit) return llvm::PreservedAnalyses::none();
    llvm::PreservedAnalyses preserved;
    preserved.preserveSet<llvm::CFGAnalyses>();
    return preserved;
}

}
