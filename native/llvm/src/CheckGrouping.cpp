#include "CheckGrouping.h"

#include "RangeCheck.h"
#include "llvm/ADT/PostOrderIterator.h"
#include "llvm/ADT/SmallPtrSet.h"
#include "llvm/Analysis/LoopInfo.h"
#include "llvm/Analysis/ValueTracking.h"
#include "llvm/IR/IRBuilder.h"
#include "llvm/IR/IntrinsicInst.h"
#include "llvm/IR/MDBuilder.h"
#include "llvm/Transforms/Utils/BasicBlockUtils.h"
#include "llvm/Transforms/Utils/Cloning.h"
#include "llvm/Transforms/Utils/SSAUpdater.h"

namespace sora {

namespace {

constexpr char kClonedLoop[] = "loop_constrainer.loop.clone";
constexpr size_t kFewestChecks = 3;
constexpr unsigned kMostInstructions = 160;
constexpr unsigned kLongestTail = 40;
constexpr uint32_t kLikely = 1 << 20;

bool isPlain(const llvm::Instruction& instruction) {
    if (instruction.isTerminator() || instruction.isEHPad() || llvm::isa<llvm::PHINode, llvm::AllocaInst>(instruction)) return false;
    return !llvm::isa<llvm::CallBase>(instruction) || llvm::isa<llvm::IntrinsicInst>(instruction);
}

bool isShared(const llvm::BasicBlock& block) { return !block.getSinglePredecessor() || block.hasAddressTaken(); }

class Group {
public:
    explicit Group(const RangeCheck& first) : first_(first), lowest_(first.offset), highest_(first.offset) { checks_.push_back(first); }

    void extend() {
        unsigned size = 0;
        for (;;) {
            auto& last = checks_.back();
            if (isShared(*last.inside)) return;
            auto next = RangeCheck::of(*last.inside);
            if (!next || !next->isBeside(first_)) return;
            for (auto& instruction : *last.inside) {
                if (&instruction == next->branch) break;
                if (!isPlain(instruction)) return;
                ++size;
                writes_ |= instruction.mayWriteToMemory();
            }
            if (size > kMostInstructions) return;
            checks_.push_back(*next);
            lowest_ = std::min(lowest_, next->offset);
            highest_ = std::max(highest_, next->offset);
        }
    }

    bool isWorthwhile() const {
        return checks_.size() >= kFewestChecks && highest_ - lowest_ <= INT32_MAX && !isShared(*checks_.back().inside) &&
               (first_.base || lowest_ >= 0);
    }

    bool failsAlike() const {
        return !writes_ && llvm::all_of(checks_, [&](const RangeCheck& check) { return check.outside == first_.outside; }) &&
               !llvm::isa<llvm::PHINode>(first_.outside->front());
    }

    llvm::Value* test(llvm::IRBuilder<>& builder) const {
        auto* length = first_.length;
        if (!first_.base) return builder.CreateICmpUGT(length, llvm::ConstantInt::getSigned(length->getType(), highest_));
        auto* wide = builder.getInt64Ty();
        auto* start = builder.CreateAdd(first_.base, llvm::ConstantInt::getSigned(length->getType(), lowest_));
        auto* end = builder.CreateNUWAdd(builder.CreateZExt(start, wide), builder.getInt64(static_cast<uint64_t>(highest_ - lowest_)));
        return builder.CreateICmpULT(end, builder.CreateZExt(length, wide));
    }

    void merge() {
        llvm::IRBuilder<> builder(first_.branch);
        auto* condition = test(builder);
        first_.branch->setCondition(first_.branch->getSuccessor(0) == first_.inside ? condition : builder.CreateNot(condition));
        for (auto& check : llvm::drop_begin(checks_)) {
            first_.outside->removePredecessor(check.branch->getParent());
            llvm::BranchInst::Create(check.inside, check.branch->getIterator());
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

    llvm::BasicBlock* end() const { return checks_.back().inside; }

private:
    void nameIndexes(llvm::BasicBlock& fast, llvm::ValueToValueMapTy& values) const {
        if (!first_.base || !llvm::isKnownNonNegative(first_.length, fast.getDataLayout())) return;
        llvm::IRBuilder<> builder(&fast);
        for (auto& check : checks_) {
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
    int64_t lowest_;
    int64_t highest_;
    bool writes_ = false;
};

llvm::SmallPtrSet<llvm::BasicBlock*, 16> remainders(llvm::LoopInfo& loops) {
    llvm::SmallPtrSet<llvm::BasicBlock*, 16> blocks;
    for (auto* loop : loops.getLoopsInPreorder()) {
        auto* latch = loop->getLoopLatch();
        if (latch && latch->getTerminator()->getMetadata(kClonedLoop)) blocks.insert_range(loop->blocks());
    }
    return blocks;
}

}

llvm::PreservedAnalyses CheckGroupingPass::run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses) {
    auto rare = remainders(analyses.getResult<llvm::LoopAnalysis>(function));
    llvm::SmallPtrSet<llvm::BasicBlock*, 16> covered;
    llvm::SmallVector<Group, 8> groups;
    llvm::ReversePostOrderTraversal<llvm::Function*> order(&function);
    for (auto* block : order) {
        if (rare.contains(block) || covered.contains(block)) continue;
        auto check = RangeCheck::of(*block);
        if (!check) continue;
        Group group(*check);
        group.extend();
        if (!group.isWorthwhile()) continue;
        for (auto* next = block; next != group.end(); next = RangeCheck::of(*next)->inside) covered.insert(next);
        groups.push_back(std::move(group));
    }
    if (groups.empty()) return llvm::PreservedAnalyses::all();
    for (auto& group : llvm::reverse(groups)) {
        if (group.failsAlike()) group.merge();
        else group.copy();
    }
    return llvm::PreservedAnalyses::none();
}

}
