#include "ChangeProbing.h"

#include "UpdateLoop.h"
#include "llvm/IR/IRBuilder.h"
#include "llvm/Transforms/Utils/Cloning.h"
#include "llvm/Transforms/Utils/ScalarEvolutionExpander.h"

namespace sora {

namespace {

constexpr uint64_t kProbed = 65;
constexpr uint64_t kUpdated = 256;
constexpr unsigned kStartBudget = 6;

class ChangeProbing {
public:
    ChangeProbing(const UpdateLoop& update, llvm::ScalarEvolution& evolution)
        : update_(update), function_(*update.exit->getParent()), preheader_(update.loop->getLoopPreheader()),
          latch_(update.loop->getLoopLatch()), expander_(evolution, function_.getDataLayout(), "") {}

    bool canExpand(const llvm::TargetTransformInfo& costs) {
        auto* position = preheader_->getTerminator();
        return llvm::all_of(update_.checks, [&](auto& check) {
            return expander_.isSafeToExpandAt(check.start, position) &&
                   !expander_.isHighCostExpansion(check.start, update_.loop, kStartBudget, &costs, position);
        });
    }

    void apply() {
        for (auto& check : update_.checks) {
            starts_.push_back(expander_.expandCodeFor(check.start, check.index->getType(), preheader_->getTerminator()));
        }
        auto* choice = block();
        auto* probe = block();
        auto* clean = block();
        auto* stretch = block();
        auto* enter = block();
        auto* leave = block();
        auto* start = update_.counter->getIncomingValueForBlock(preheader_);
        auto* type = start->getType();
        preheader_->getTerminator()->setSuccessor(0, choice);

        llvm::IRBuilder<> choosing(choice);
        position_ = choosing.CreatePHI(type, 3);
        auto* remaining = choosing.CreateBinaryIntrinsic(llvm::Intrinsic::ssub_sat, update_.limit, position_);
        auto* isLong = choosing.CreateICmpSGT(remaining, llvm::ConstantInt::get(type, kProbed));
        choosing.CreateCondBr(checkRange(choosing, *start, isLong), probe, enter);

        auto* changed = cloneBody(*probe, *clean, *stretch);
        changed->setName("changed");
        llvm::IRBuilder<> moving(clean);
        auto* following = moving.CreateAdd(position_, llvm::ConstantInt::get(type, kProbed));
        moving.CreateBr(choice);

        llvm::IRBuilder<> stretching(stretch);
        auto* isLonger = stretching.CreateICmpSGT(remaining, llvm::ConstantInt::get(type, kUpdated));
        auto* near = stretching.CreateAdd(position_, llvm::ConstantInt::get(type, kUpdated));
        auto* nearest = stretching.CreateSelect(isLonger, near, update_.limit);
        stretching.CreateBr(enter);

        llvm::IRBuilder<> entering(enter);
        auto* bound = entering.CreatePHI(type, 2);
        bound->addIncoming(update_.limit, choice);
        bound->addIncoming(nearest, stretch);
        entering.CreateBr(update_.loop->getHeader());

        auto* branch = latch_->getTerminator();
        llvm::IRBuilder<> closing(branch);
        auto* repeat = closing.CreateCondBr(closing.CreateICmp(update_.continues, update_.step, bound), update_.loop->getHeader(), leave);
        repeat->setMetadata(kProbedName, llvm::MDNode::get(function_.getContext(), {}));
        llvm::IRBuilder<> leaving(leave);
        leaving.SetCurrentDebugLocation(branch->getDebugLoc());
        leaving.CreateCondBr(leaving.CreateICmp(update_.continues, update_.step, update_.limit), choice, update_.exit);
        branch->eraseFromParent();
        update_.exit->replacePhiUsesWith(latch_, leave);

        update_.counter->replaceIncomingBlockWith(preheader_, enter);
        update_.counter->setIncomingValueForBlock(enter, position_);
        position_->addIncoming(start, preheader_);
        position_->addIncoming(following, clean);
        position_->addIncoming(update_.step, leave);
    }

private:
    llvm::BasicBlock* block() { return llvm::BasicBlock::Create(function_.getContext(), "", &function_, update_.loop->getHeader()); }

    llvm::Value* checkRange(llvm::IRBuilder<>& builder, llvm::Value& start, llvm::Value* isLong) {
        for (auto [check, origin] : llvm::zip(update_.checks, starts_)) {
            auto* type = check.index->getType();
            auto* passed = builder.CreateZExtOrTrunc(builder.CreateSub(position_, &start), type);
            auto* first = builder.CreateAdd(origin, builder.CreateMul(passed, llvm::ConstantInt::get(type, check.step)));
            auto* last = builder.CreateAdd(first, llvm::ConstantInt::get(type, check.step * (kProbed - 1)));
            isLong = builder.CreateAnd(isLong, builder.CreateICmpULE(first, last));
            isLong = builder.CreateAnd(isLong, builder.CreateICmpULT(last, check.length));
            firsts_.push_back(first);
        }
        return isLong;
    }

    llvm::Value* cloneBody(llvm::BasicBlock& probe, llvm::BasicBlock& clean, llvm::BasicBlock& stretch) {
        llvm::SmallVector<llvm::BasicBlock*, 8> blocks;
        for (auto* original : update_.loop->blocks()) {
            auto* copy = llvm::CloneBasicBlock(original, values_, ".probe", &function_);
            copy->moveBefore(&clean);
            values_[original] = copy;
            blocks.push_back(copy);
        }
        llvm::remapInstructionsInBlocks(blocks, values_);
        for (auto* copy : blocks) {
            for (auto& instruction : *copy) {
                if (!llvm::isa<llvm::GetElementPtrInst>(instruction)) instruction.dropPoisonGeneratingAnnotations();
            }
        }
        auto* header = llvm::cast<llvm::BasicBlock>(values_[update_.loop->getHeader()]);
        auto* latch = llvm::cast<llvm::BasicBlock>(values_[latch_]);
        llvm::IRBuilder<>(&probe).CreateBr(header);

        llvm::IRBuilder<> builder(header, header->begin());
        auto* wide = builder.getInt64Ty();
        auto* index = builder.CreatePHI(wide, 2);
        auto* seen = builder.CreatePHI(builder.getInt1Ty(), 2);
        builder.SetInsertPoint(header->getFirstInsertionPt());
        auto* counter = llvm::cast<llvm::PHINode>(values_[update_.counter]);
        counter->replaceAllUsesWith(builder.CreateAdd(position_, builder.CreateZExtOrTrunc(index, counter->getType())));
        counter->eraseFromParent();
        for (auto [check, first] : llvm::zip(update_.checks, firsts_)) replaceIndex(builder, check, *first, *index);
        llvm::cast<llvm::StoreInst>(values_[update_.store])->eraseFromParent();

        auto* branch = latch->getTerminator();
        builder.SetInsertPoint(branch);
        auto* changed = builder.CreateOr(seen, builder.CreateICmpNE(values_[update_.old], valueOf(update_.store->getValueOperand())));
        auto* next = builder.CreateAdd(index, builder.getInt64(1), "", true, true);
        auto* finish = llvm::BasicBlock::Create(function_.getContext(), "", &function_, &clean);
        auto* repeat = builder.CreateCondBr(builder.CreateICmpNE(next, builder.getInt64(kProbed)), header, finish);
        repeat->setMetadata(llvm::LLVMContext::MD_loop, vectorization());
        branch->eraseFromParent();
        llvm::IRBuilder<>(finish).CreateCondBr(changed, &stretch, &clean);
        index->addIncoming(builder.getInt64(0), &probe);
        index->addIncoming(next, latch);
        seen->addIncoming(builder.getFalse(), &probe);
        seen->addIncoming(changed, latch);
        return changed;
    }

    llvm::Value* valueOf(llvm::Value* original) {
        auto copy = values_.find(original);
        return copy == values_.end() ? original : static_cast<llvm::Value*>(copy->second);
    }

    void replaceIndex(llvm::IRBuilder<>& builder, const IndexCheck& check, llvm::Value& first, llvm::Value& index) {
        auto* branch = llvm::cast<llvm::BranchInst>(values_[check.branch]);
        llvm::IRBuilder<>(branch).CreateBr(llvm::cast<llvm::BasicBlock>(values_[check.inside]));
        branch->eraseFromParent();
        auto* distance = builder.CreateMul(&index, builder.getInt64(check.step), "", true, true);
        auto* wide = builder.CreateAdd(builder.CreateZExt(&first, builder.getInt64Ty()), distance, "", true, true);
        auto* copy = valueOf(check.index);
        for (auto* user : llvm::make_early_inc_range(copy->users())) {
            auto* extension = llvm::dyn_cast<llvm::ZExtInst>(user);
            if (extension && extension->getType()->isIntegerTy(64)) extension->replaceAllUsesWith(wide);
        }
        copy->replaceAllUsesWith(builder.CreateZExtOrTrunc(wide, copy->getType()));
    }

    llvm::MDNode* vectorization() const {
        auto& context = function_.getContext();
        auto option = [&](const char* name, unsigned value) {
            auto* number = llvm::ConstantAsMetadata::get(llvm::ConstantInt::get(llvm::Type::getInt32Ty(context), value));
            return llvm::MDNode::get(context, {llvm::MDString::get(context, name), number});
        };
        auto* node = llvm::MDNode::getDistinct(context, {nullptr, option("llvm.loop.vectorize.width", 4), option("llvm.loop.interleave.count", 2)});
        node->replaceOperandWith(0, node);
        return node;
    }

    const UpdateLoop& update_;
    llvm::Function& function_;
    llvm::BasicBlock* preheader_;
    llvm::BasicBlock* latch_;
    llvm::SCEVExpander expander_;
    llvm::PHINode* position_ = nullptr;
    llvm::SmallVector<llvm::Value*, 2> starts_;
    llvm::SmallVector<llvm::Value*, 2> firsts_;
    llvm::ValueToValueMapTy values_;
};

bool probeNext(llvm::Function& function, llvm::FunctionAnalysisManager& analyses) {
    auto& evolution = analyses.getResult<llvm::ScalarEvolutionAnalysis>(function);
    auto& dominators = analyses.getResult<llvm::DominatorTreeAnalysis>(function);
    auto& costs = analyses.getResult<llvm::TargetIRAnalysis>(function);
    for (auto* loop : analyses.getResult<llvm::LoopAnalysis>(function).getLoopsInPreorder()) {
        auto update = UpdateLoop::of(*loop, evolution, dominators);
        if (!update) continue;
        ChangeProbing probing(*update, evolution);
        if (!probing.canExpand(costs)) continue;
        probing.apply();
        return true;
    }
    return false;
}

}

llvm::PreservedAnalyses ChangeProbingPass::run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses) {
    if (analyses.getResult<llvm::LoopAnalysis>(function).empty()) return llvm::PreservedAnalyses::all();
    bool isChanged = false;
    while (probeNext(function, analyses)) {
        analyses.invalidate(function, llvm::PreservedAnalyses::none());
        isChanged = true;
    }
    return isChanged ? llvm::PreservedAnalyses::none() : llvm::PreservedAnalyses::all();
}

}
