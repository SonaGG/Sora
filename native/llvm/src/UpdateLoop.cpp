#include "UpdateLoop.h"

#include "llvm/Analysis/ScalarEvolutionExpressions.h"
#include "llvm/Analysis/ValueTracking.h"
#include "llvm/IR/PatternMatch.h"

namespace sora {

namespace {

using namespace llvm::PatternMatch;

constexpr uint64_t kLargestStep = 64;
constexpr unsigned kLargestLoop = 48;

class Reader {
public:
    Reader(llvm::Loop& loop, llvm::ScalarEvolution& evolution, const llvm::DominatorTree& dominators)
        : loop_(loop), evolution_(evolution), dominators_(dominators), latch_(loop.getLoopLatch()) {}

    std::optional<UpdateLoop> read() {
        if (!latch_ || !loop_.isInnermost() || !loop_.getLoopPreheader() || !readCounter()) return std::nullopt;
        unsigned size = 0;
        for (auto* block : loop_.blocks()) {
            size += block->size();
            if (size > kLargestLoop || !readBlock(*block)) return std::nullopt;
        }
        if (!result_.store || !readUpdate()) return std::nullopt;
        return result_;
    }

private:
    bool readCounter() {
        auto* header = loop_.getHeader();
        auto* branch = llvm::dyn_cast<llvm::BranchInst>(latch_->getTerminator());
        if (!branch || !branch->isConditional() || branch->hasMetadata(kProbedName) || !llvm::hasSingleElement(header->phis())) return false;
        auto* test = llvm::dyn_cast<llvm::ICmpInst>(branch->getCondition());
        auto* counter = &*header->phis().begin();
        if (!test || !(counter->getType()->isIntegerTy(32) || counter->getType()->isIntegerTy(64))) return false;
        bool continuesOnTrue = branch->getSuccessor(0) == header;
        auto continues = continuesOnTrue ? test->getPredicate() : test->getInversePredicate();
        auto* step = llvm::dyn_cast<llvm::Instruction>(counter->getIncomingValueForBlock(latch_));
        auto* limit = test->getOperand(1);
        if (limit == step) {
            limit = test->getOperand(0);
            continues = llvm::CmpInst::getSwappedPredicate(continues);
        } else if (test->getOperand(0) != step) {
            return false;
        }
        if (!step || !match(step, m_Add(m_Specific(counter), m_One())) || !loop_.isLoopInvariant(limit)) return false;
        if (continues != llvm::CmpInst::ICMP_SLT && continues != llvm::CmpInst::ICMP_NE) return false;
        result_ = {&loop_, counter, step, limit, branch->getSuccessor(continuesOnTrue ? 1 : 0), continues, nullptr, nullptr, {}};
        return !loop_.contains(result_.exit);
    }

    bool readBlock(llvm::BasicBlock& block) {
        for (auto& instruction : block) {
            if (auto* store = llvm::dyn_cast<llvm::StoreInst>(&instruction)) {
                if (result_.store || !store->isSimple()) return false;
                result_.store = store;
            } else if (auto* load = llvm::dyn_cast<llvm::LoadInst>(&instruction)) {
                if (!load->isSimple() || !dominators_.dominates(&block, latch_) || !isForeseeable(*load)) return false;
            } else if (!instruction.isTerminator() && !llvm::isa<llvm::PHINode>(instruction) && !isPlain(instruction)) {
                return false;
            }
        }
        if (&block == latch_) return true;
        auto* branch = llvm::dyn_cast<llvm::BranchInst>(block.getTerminator());
        if (!branch) return false;
        return llvm::all_of(branch->successors(), [&](auto* successor) { return loop_.contains(successor); }) || readCheck(*branch);
    }

    bool isForeseeable(llvm::LoadInst& load) {
        if (!load.getType()->isIntOrIntVectorTy() && !load.getType()->isFloatingPointTy()) return false;
        auto* address = evolution_.getSCEV(load.getPointerOperand());
        if (evolution_.isLoopInvariant(address, &loop_)) return true;
        auto* recurrence = llvm::dyn_cast<llvm::SCEVAddRecExpr>(address);
        return recurrence ? recurrence->getLoop() == &loop_ && recurrence->isAffine() : isCheckedElement(load);
    }

    bool isCheckedElement(const llvm::LoadInst& load) const {
        auto* element = llvm::dyn_cast<llvm::GetElementPtrInst>(load.getPointerOperand());
        if (!element || element->getNumIndices() != 1 || !loop_.isLoopInvariant(element->getPointerOperand())) return false;
        llvm::Value* index;
        if (!match(element->getOperand(1), m_ZExt(m_Value(index)))) return false;
        return llvm::any_of(result_.checks, [&](auto& check) {
            return check.index == index && dominators_.dominates(check.branch->getParent(), load.getParent());
        });
    }

    static bool isPlain(const llvm::Instruction& instruction) {
        auto* type = instruction.getType();
        bool isManaged = type->isPointerTy() && !llvm::isa<llvm::GetElementPtrInst>(instruction);
        return !isManaged && llvm::isSafeToSpeculativelyExecute(&instruction);
    }

    bool readCheck(llvm::BranchInst& branch) {
        auto* test = llvm::dyn_cast<llvm::ICmpInst>(branch.getCondition());
        if (!test) return false;
        bool staysOnTrue = loop_.contains(branch.getSuccessor(0));
        auto* outside = branch.getSuccessor(staysOnTrue ? 1 : 0);
        if (loop_.contains(outside) || !llvm::isa<llvm::UnreachableInst>(outside->getTerminator())) return false;
        auto stays = staysOnTrue ? test->getPredicate() : test->getInversePredicate();
        auto* index = test->getOperand(0);
        auto* length = test->getOperand(1);
        if (loop_.isLoopInvariant(index)) {
            std::swap(index, length);
            stays = llvm::CmpInst::getSwappedPredicate(stays);
        }
        if (stays != llvm::CmpInst::ICMP_ULT || !loop_.isLoopInvariant(length)) return false;
        auto* recurrence = llvm::dyn_cast<llvm::SCEVAddRecExpr>(evolution_.getSCEV(index));
        if (!recurrence || recurrence->getLoop() != &loop_ || !recurrence->isAffine()) return false;
        auto* step = llvm::dyn_cast<llvm::SCEVConstant>(recurrence->getStepRecurrence(evolution_));
        if (!step || step->getAPInt().isZero() || step->getAPInt().ugt(kLargestStep)) return false;
        auto* inside = branch.getSuccessor(staysOnTrue ? 0 : 1);
        result_.checks.push_back({&branch, inside, index, length, recurrence->getStart(), step->getAPInt().getZExtValue()});
        return true;
    }

    bool readUpdate() {
        auto& store = *result_.store;
        auto* type = store.getValueOperand()->getType();
        auto* source = store.getParent()->getSinglePredecessor();
        if (!type->isIntegerTy(32) || !source || !dominators_.dominates(source, latch_)) return false;
        auto* branch = llvm::dyn_cast<llvm::BranchInst>(source->getTerminator());
        if (!branch || !branch->isConditional()) return false;
        auto* test = llvm::dyn_cast<llvm::ICmpInst>(branch->getCondition());
        if (!test || !test->isEquality()) return false;
        bool updatesOnTrue = branch->getSuccessor(0) == store.getParent();
        if (updatesOnTrue != (test->getPredicate() == llvm::CmpInst::ICMP_NE)) return false;
        for (unsigned index = 0; index < 2; ++index) {
            auto* load = llvm::dyn_cast<llvm::LoadInst>(test->getOperand(index));
            if (!load || test->getOperand(1 - index) != store.getValueOperand() || !loop_.contains(load)) continue;
            if (evolution_.getSCEV(load->getPointerOperand()) != evolution_.getSCEV(store.getPointerOperand())) continue;
            result_.old = load;
            return true;
        }
        return false;
    }

    llvm::Loop& loop_;
    llvm::ScalarEvolution& evolution_;
    const llvm::DominatorTree& dominators_;
    llvm::BasicBlock* latch_;
    UpdateLoop result_{};
};

}

std::optional<UpdateLoop> UpdateLoop::of(llvm::Loop& loop, llvm::ScalarEvolution& evolution, const llvm::DominatorTree& dominators) {
    return Reader(loop, evolution, dominators).read();
}

}
