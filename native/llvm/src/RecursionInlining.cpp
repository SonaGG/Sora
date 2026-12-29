#include "RecursionInlining.h"

#include "llvm/IR/InstIterator.h"
#include "llvm/IR/Instructions.h"
#include "llvm/IR/Module.h"
#include "llvm/Transforms/Utils/Cloning.h"

namespace sora {

namespace {

constexpr size_t kMaximumSize = 120;
constexpr size_t kMaximumCalls = 2;

llvm::SmallVector<llvm::CallInst*, 4> selfCalls(llvm::Function& function) {
    llvm::SmallVector<llvm::CallInst*, 4> calls;
    for (auto& instruction : llvm::instructions(function)) {
        auto* call = llvm::dyn_cast<llvm::CallInst>(&instruction);
        if (call && call->getCalledFunction() == &function) calls.push_back(call);
    }
    return calls;
}

bool isCandidate(llvm::Function& function) {
    if (function.isDeclaration() || function.hasAvailableExternallyLinkage() || function.isVarArg()) return false;
    if (function.hasFnAttribute(llvm::Attribute::NoInline) || function.hasFnAttribute(llvm::Attribute::Cold) || function.hasOptSize()) return false;
    return function.getInstructionCount() <= kMaximumSize;
}

void separateFailures(llvm::Function& function) {
    for (auto& block : function) {
        if (!llvm::isa<llvm::UnreachableInst>(block.getTerminator())) continue;
        for (auto& instruction : block) {
            if (auto* call = llvm::dyn_cast<llvm::CallBase>(&instruction)) call->addFnAttr(llvm::Attribute::NoMerge);
        }
    }
}

bool inlineOnce(llvm::Function& function) {
    auto calls = selfCalls(function);
    if (calls.empty() || calls.size() > kMaximumCalls) return false;
    if (llvm::any_of(calls, [](auto* call) { return call->isMustTailCall() || call->isNoInline(); })) return false;
    separateFailures(function);
    llvm::ValueToValueMapTy values;
    auto* body = llvm::CloneFunction(&function, values);
    auto isChanged = false;
    for (auto* call : calls) {
        call->setCalledFunction(body);
        llvm::InlineFunctionInfo info;
        if (llvm::InlineFunction(*call, info).isSuccess()) isChanged = true;
        else call->setCalledFunction(&function);
    }
    body->eraseFromParent();
    return isChanged;
}

}

llvm::PreservedAnalyses RecursionInliningPass::run(llvm::Module& module, llvm::ModuleAnalysisManager&) {
    llvm::SmallVector<llvm::Function*, 16> candidates;
    for (auto& function : module) {
        if (isCandidate(function)) candidates.push_back(&function);
    }
    auto isChanged = false;
    for (auto* function : candidates) isChanged |= inlineOnce(*function);
    return isChanged ? llvm::PreservedAnalyses::none() : llvm::PreservedAnalyses::all();
}

}
