#include "CheckGrouping.h"

#include "RangeCheck.h"
#include "llvm/ADT/PostOrderIterator.h"
#include "llvm/ADT/SmallPtrSet.h"
#include "llvm/Analysis/LoopInfo.h"
#include "llvm/Analysis/ScalarEvolution.h"
#include "llvm/Analysis/ValueTracking.h"
#include "llvm/IR/Dominators.h"
#include "llvm/IR/IRBuilder.h"
#include "llvm/IR/IntrinsicInst.h"
#include "llvm/IR/MDBuilder.h"
#include "llvm/Transforms/Utils/BasicBlockUtils.h"
#include "llvm/Transforms/Utils/Cloning.h"
#include "llvm/Transforms/Utils/LoopUtils.h"
#include "llvm/Transforms/Utils/SSAUpdater.h"

namespace sora {

namespace {

constexpr char kClonedLoop[] = "loop_constrainer.loop.clone";
constexpr size_t kFewestSaved = 2;
constexpr size_t kMostSpans = 4;
constexpr unsigned kMostInstructions = 160;
constexpr unsigned kLongestTail = 40;
constexpr uint32_t kLikely = 1 << 20;

bool isPlain(const llvm::Instruction& instruction) {
    if (instruction.isTerminator() || instruction.isEHPad() || llvm::isa<llvm::PHINode, llvm::AllocaInst>(instruction)) return false;
    return !llvm::isa<llvm::CallBase>(instruction) || llvm::isa<llvm::IntrinsicInst>(instruction);
}

bool isShared(const llvm::BasicBlock& block) { return !block.getSinglePredecessor() || block.hasAddressTaken(); }

struct Span {
    llvm::Value* base;
    llvm::Value* length;
    int64_t lowest;
    int64_t highest;

    llvm::Value* contains(llvm::IRBuilder<>& builder) const {
        auto* type = length->getType();
        if (!base) return builder.CreateICmpUGT(length, llvm::ConstantInt::getSigned(type, highest));
        auto* start = builder.CreateAdd(base, llvm::ConstantInt::getSigned(type, lowest));
        auto* limit = builder.CreateBinaryIntrinsic(llvm::Intrinsic::usub_sat, length, llvm::ConstantInt::getSigned(type, highest - lowest));
        return builder.CreateICmpULT(start, limit);
    }
};

class Group {
public:
    Group(const RangeCheck& first, const llvm::DominatorTree& dominators) : first_(first), dominators_(dominators) {
        bool grows = cover(first);
        while (grows) grows = extend();
    }

    bool isWorthwhile() {
        if (checks_.empty()) return false;
        needsCopy_ = writes_ || !failsAlone();
        size_t saved = checks_.size() - spans_.size();
        return needsCopy_ ? saved >= kFewestSaved && !isShared(*end()) : saved > 0;
    }

    void apply() {
        if (needsCopy_) copy();
        else merge();
    }

    llvm::BasicBlock* end() const { return checks_.back().inside; }

private:
    bool extend() {
        auto& block = *end();
        if (isShared(block)) return false;
        auto next = RangeCheck::of(block);
        if (!next) return false;
        for (auto& instruction : block) {
            if (&instruction == next->branch) break;
            if (!isPlain(instruction) || ++size_ > kMostInstructions) return false;
        }
        if (!cover(*next)) return false;
        writes_ |= llvm::any_of(block, [](const llvm::Instruction& instruction) { return instruction.mayWriteToMemory(); });
        return true;
    }

    bool isReady(const llvm::Value* value) const {
        auto* instruction = llvm::dyn_cast_or_null<llvm::Instruction>(value);
        return !instruction || dominators_.dominates(instruction, first_.branch);
    }

    bool cover(const RangeCheck& check) {
        auto* span = llvm::find_if(spans_, [&](const Span& known) { return known.base == check.base && known.length == check.length; });
        if (span == spans_.end()) {
            if (check.followsPrevious || spans_.size() == kMostSpans || !isReady(check.base) || !isReady(check.length)) return false;
            if (!check.base && check.offset < 0) return false;
            spans_.push_back({check.base, check.length, check.offset, check.offset});
        } else {
            auto lowest = std::min(span->lowest, check.offset);
            auto highest = std::max(span->highest, check.offset);
            if (check.followsPrevious && span->highest != check.offset - 1) return false;
            if (highest - lowest > INT32_MAX || (!check.base && lowest < 0)) return false;
            span->lowest = lowest;
            span->highest = highest;
        }
        checks_.push_back(check);
        return true;
    }

    bool failsAlone() const {
        llvm::SmallPtrSet<const llvm::BasicBlock*, 8> chain;
        for (auto& check : llvm::drop_begin(checks_)) chain.insert(check.branch->getParent());
        return llvm::all_of(chain, [&](const llvm::BasicBlock* block) {
            return llvm::all_of(*block, [&](const llvm::Instruction& instruction) {
                return llvm::all_of(instruction.uses(), [&](const llvm::Use& use) {
                    auto* user = llvm::cast<llvm::Instruction>(use.getUser());
                    auto* phi = llvm::dyn_cast<llvm::PHINode>(user);
                    auto* place = phi ? phi->getIncomingBlock(use) : user->getParent();
                    return chain.contains(place) || dominators_.dominates(end(), place);
                });
            });
        }) && llvm::none_of(checks_, [](const RangeCheck& check) { return llvm::isa<llvm::PHINode>(check.outside->front()); });
    }

    llvm::Value* test(llvm::IRBuilder<>& builder) const {
        auto* result = spans_.front().contains(builder);
        for (auto& span : llvm::drop_begin(spans_)) result = builder.CreateAnd(result, span.contains(builder));
        return result;
    }

    void merge() {
        auto* origin = first_.branch->getParent();
        auto* failure = checks_.back().outside;
        for (auto& check : llvm::reverse(llvm::drop_end(checks_))) {
            auto* block = llvm::BasicBlock::Create(origin->getContext(), "", origin->getParent(), check.outside);
            llvm::IRBuilder<> builder(block);
            builder.SetCurrentDebugLocation(check.branch->getDebugLoc());
            auto* index = llvm::ConstantInt::getSigned(check.length->getType(), check.offset);
            auto* position = check.base ? builder.CreateAdd(check.base, index) : index;
            builder.CreateCondBr(builder.CreateICmpULT(position, check.length), failure, check.outside);
            failure = block;
        }
        llvm::IRBuilder<> builder(first_.branch);
        auto* weights = llvm::MDBuilder(origin->getContext()).createBranchWeights(kLikely, 1);
        builder.CreateCondBr(test(builder), first_.inside, failure, weights);
        first_.branch->eraseFromParent();
        for (auto& check : llvm::drop_begin(checks_)) {
            llvm::BranchInst::Create(check.inside, check.branch->getIterator())->setDebugLoc(check.branch->getDebugLoc());
            check.branch->eraseFromParent();
        }
    }

    void copy() {
        auto* origin = first_.branch->getParent();
        auto* rest = splitTail();
        auto* slow = llvm::SplitBlock(origin, first_.branch);
        auto* fast = llvm::BasicBlock::Create(origin->getContext(), "", origin->getParent(), slow);
        llvm::ValueToValueMapTy values;
        nameIndexes(*fast, values);
        llvm::SmallVector<llvm::Instruction*, 64> originals;
        for (auto& check : checks_) {
            for (auto& instruction : *check.inside) {
                if (instruction.isTerminator()) break;
                originals.push_back(&instruction);
            }
        }
        for (auto* original : originals) {
            if (values.count(original)) continue;
            auto* clone = original->clone();
            clone->insertInto(fast, fast->end());
            values[original] = clone;
            llvm::RemapInstruction(clone, values, llvm::RF_NoModuleLevelChanges | llvm::RF_IgnoreMissingLocals);
        }
        llvm::BranchInst::Create(rest, fast)->setDebugLoc(first_.branch->getDebugLoc());
        llvm::IRBuilder<> builder(origin->getTerminator());
        auto* weights = llvm::MDBuilder(origin->getContext()).createBranchWeights(kLikely, 1);
        builder.CreateCondBr(test(builder), fast, slow, weights);
        origin->getTerminator()->eraseFromParent();
        for (auto* original : originals) join(*original, *values[original], *fast);
    }

    void nameIndexes(llvm::BasicBlock& fast, llvm::ValueToValueMapTy& values) const {
        llvm::IRBuilder<> builder(&fast);
        for (auto& check : checks_) {
            if (!check.base || !llvm::isKnownNonNegative(check.length, fast.getDataLayout())) continue;
            if (check.index == check.base || check.offset < 0 || values.count(check.index)) continue;
            auto* offset = llvm::ConstantInt::getSigned(check.index->getType(), check.offset);
            values[check.index] = builder.CreateNSWAdd(check.base, offset);
        }
    }

    llvm::BasicBlock* splitTail() {
        auto* tail = checks_.back().inside;
        auto position = tail->begin();
        for (unsigned count = 0; count < kLongestTail && isPlain(*position); ++count) ++position;
        return llvm::SplitBlock(tail, position);
    }

    static void join(llvm::Instruction& original, llvm::Value& clone, llvm::BasicBlock& fast) {
        llvm::SmallVector<llvm::Use*, 8> outside;
        for (auto& use : original.uses()) {
            auto* user = llvm::cast<llvm::Instruction>(use.getUser());
            if (user->getParent() != original.getParent()) outside.push_back(&use);
        }
        if (outside.empty()) return;
        llvm::SSAUpdater updater;
        updater.Initialize(original.getType(), original.getName());
        updater.AddAvailableValue(original.getParent(), &original);
        updater.AddAvailableValue(&fast, &clone);
        for (auto* use : outside) updater.RewriteUse(*use);
    }

    RangeCheck first_;
    llvm::SmallVector<RangeCheck, 8> checks_;
    llvm::SmallVector<Span, 4> spans_;
    const llvm::DominatorTree& dominators_;
    unsigned size_ = 0;
    bool writes_ = false;
    bool needsCopy_ = false;
};

bool isMarked(const llvm::Loop& loop) {
    auto* latch = loop.getLoopLatch();
    return (latch && latch->getTerminator()->getMetadata(kClonedLoop)) || llvm::getBooleanLoopAttribute(&loop, "llvm.loop.isvectorized");
}

bool mayBecomeVector(const llvm::Loop& loop, llvm::ScalarEvolution& evolution) {
    if (!loop.isInnermost()) return false;
    llvm::SmallVector<llvm::BasicBlock*, 8> exiting;
    loop.getExitingBlocks(exiting);
    if (!llvm::all_of(exiting, [&](auto* block) { return !llvm::isa<llvm::SCEVCouldNotCompute>(evolution.getExitCount(&loop, block)); })) return false;
    return llvm::all_of(loop.blocks(), [](const llvm::BasicBlock* block) {
        return llvm::all_of(*block, [](const llvm::Instruction& instruction) {
            return !llvm::isa<llvm::CallBase>(instruction) || llvm::isa<llvm::IntrinsicInst>(instruction);
        });
    });
}

}

llvm::PreservedAnalyses CheckGroupingPass::run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses) {
    auto& evolution = analyses.getResult<llvm::ScalarEvolutionAnalysis>(function);
    llvm::SmallPtrSet<llvm::BasicBlock*, 16> skipped;
    for (auto* loop : analyses.getResult<llvm::LoopAnalysis>(function).getLoopsInPreorder()) {
        if (isMarked(*loop) || (!isLast_ && mayBecomeVector(*loop, evolution))) skipped.insert_range(loop->blocks());
    }
    auto& dominators = analyses.getResult<llvm::DominatorTreeAnalysis>(function);
    llvm::SmallPtrSet<llvm::BasicBlock*, 16> covered;
    llvm::SmallVector<Group, 8> groups;
    llvm::ReversePostOrderTraversal<llvm::Function*> order(&function);
    for (auto* block : order) {
        if (skipped.contains(block) || covered.contains(block)) continue;
        auto check = RangeCheck::of(*block);
        if (!check || check->followsPrevious) continue;
        Group group(*check, dominators);
        if (!group.isWorthwhile()) continue;
        for (auto* next = block; next != group.end(); next = RangeCheck::of(*next)->inside) covered.insert(next);
        groups.push_back(std::move(group));
    }
    if (groups.empty()) return llvm::PreservedAnalyses::all();
    for (auto& group : llvm::reverse(groups)) group.apply();
    return llvm::PreservedAnalyses::none();
}

}
