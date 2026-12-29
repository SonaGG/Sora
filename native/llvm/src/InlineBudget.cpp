#include "InlineBudget.h"

#include "llvm/ADT/DenseMap.h"
#include "llvm/ADT/SCCIterator.h"
#include "llvm/Analysis/CallGraph.h"
#include "llvm/IR/InstrTypes.h"

namespace sora {

namespace {

constexpr unsigned kLargestCaller = 6000;
constexpr unsigned kSmallestCallee = 60;

using Sizes = llvm::DenseMap<const llvm::Function*, unsigned>;

bool isAbsorbed(const llvm::Function& function) {
    if (function.isDeclaration() || !function.hasLocalLinkage() || !function.hasOneUse()) return false;
    if (function.hasFnAttribute(llvm::Attribute::NoInline)) return false;
    auto* call = llvm::dyn_cast<llvm::CallBase>(function.user_back());
    return call && call->getCalledFunction() == &function;
}

void limit(llvm::Function& caller, Sizes& sizes) {
    llvm::SmallVector<llvm::Function*, 16> callees;
    unsigned total = caller.getInstructionCount();
    for (auto& block : caller) {
        for (auto& instruction : block) {
            auto* call = llvm::dyn_cast<llvm::CallBase>(&instruction);
            auto* callee = call ? call->getCalledFunction() : nullptr;
            if (!callee || callee == &caller || !isAbsorbed(*callee)) continue;
            callees.push_back(callee);
            total += sizes.lookup(callee);
        }
    }
    llvm::stable_sort(callees, [&](auto* first, auto* second) { return sizes.lookup(first) > sizes.lookup(second); });
    for (auto* callee : callees) {
        auto size = sizes.lookup(callee);
        if (total <= kLargestCaller || size < kSmallestCallee) break;
        callee->addFnAttr(llvm::Attribute::NoInline);
        total -= size;
    }
    sizes[&caller] = total;
}

}

void limitAbsorption(llvm::Module& module) {
    llvm::CallGraph graph(module);
    Sizes sizes;
    for (auto component = llvm::scc_begin(&graph); !component.isAtEnd(); ++component) {
        for (auto* node : *component) {
            auto* function = node->getFunction();
            if (function && !function->isDeclaration()) limit(*function, sizes);
        }
    }
}

}
