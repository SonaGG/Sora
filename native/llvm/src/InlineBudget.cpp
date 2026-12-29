#include "InlineBudget.h"

#include "llvm/ADT/DenseMap.h"
#include "llvm/ADT/DenseSet.h"
#include "llvm/ADT/SCCIterator.h"
#include "llvm/Analysis/CallGraph.h"
#include "llvm/IR/InstrTypes.h"

namespace sora {

namespace {

constexpr unsigned kLargestCaller = 6000;
constexpr unsigned kSmallestAbsorbed = 60;
constexpr unsigned kLargestDuplicate = 80;

bool isInlinable(const llvm::Function& function) {
    return !function.isDeclaration() && !function.hasFnAttribute(llvm::Attribute::NoInline);
}

void keepApart(llvm::Function& function) {
    if (!function.hasFnAttribute(llvm::Attribute::AlwaysInline)) function.addFnAttr(llvm::Attribute::NoInline);
}

bool isAbsorbed(const llvm::Function& function) {
    if (!function.hasLocalLinkage() || !function.hasOneUse()) return false;
    auto* call = llvm::dyn_cast<llvm::CallBase>(function.user_back());
    return call && call->getCalledFunction() == &function;
}

class Budget {
public:
    explicit Budget(llvm::Module& module) : graph_(module) {}

    void apply() {
        unsigned next = 0;
        for (auto component = llvm::scc_begin(&graph_); !component.isAtEnd(); ++component, ++next) {
            for (auto* node : *component) cycles_[node] = next;
        }
        for (auto component = llvm::scc_begin(&graph_); !component.isAtEnd(); ++component) {
            for (auto* node : *component) visit(node);
        }
    }

private:
    struct Frame {
        llvm::CallGraphNode* node;
        unsigned next;
    };

    void visit(llvm::CallGraphNode* root) {
        if (!enter(root)) return;
        while (!frames_.empty()) {
            auto& frame = frames_.back();
            if (frame.next < frame.node->size()) {
                enter((*frame.node)[frame.next++]);
                continue;
            }
            auto* node = frame.node;
            frames_.pop_back();
            limit(node);
            active_.erase(node->getFunction());
        }
    }

    bool enter(llvm::CallGraphNode* node) {
        auto* function = node->getFunction();
        if (!function || function->isDeclaration()) return false;
        if (!sizes_.try_emplace(function, function->getInstructionCount()).second) return false;
        active_.insert(function);
        frames_.push_back({node, 0});
        return true;
    }

    void limit(llvm::CallGraphNode* node) {
        auto* caller = node->getFunction();
        llvm::SmallVector<llvm::Function*, 16> absorbed;
        unsigned total = caller->getInstructionCount();
        for (auto& [site, target] : *node) {
            auto* callee = target->getFunction();
            if (!site || !callee || callee == caller || !isInlinable(*callee)) continue;
            auto size = sizes_.lookup(callee);
            if (isAbsorbed(*callee)) absorbed.push_back(callee);
            else if (size > kLargestDuplicate || active_.contains(callee)) {
                if (cycles_.lookup(target) == cycles_.lookup(node)) keepApart(*callee);
                continue;
            }
            total += size;
        }
        llvm::stable_sort(absorbed, [&](auto* first, auto* second) { return sizes_.lookup(first) > sizes_.lookup(second); });
        for (auto* callee : absorbed) {
            auto size = sizes_.lookup(callee);
            if (total <= kLargestCaller || size < kSmallestAbsorbed) break;
            keepApart(*callee);
            total -= size;
        }
        sizes_[caller] = total;
    }

    llvm::CallGraph graph_;
    llvm::DenseMap<const llvm::CallGraphNode*, unsigned> cycles_;
    llvm::DenseMap<const llvm::Function*, unsigned> sizes_;
    llvm::DenseSet<const llvm::Function*> active_;
    llvm::SmallVector<Frame, 32> frames_;
};

}

void limitAbsorption(llvm::Module& module) { Budget(module).apply(); }

}
