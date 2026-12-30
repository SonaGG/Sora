#include "LoopPolls.h"

#include "llvm/Analysis/ScalarEvolutionExpressions.h"
#include "llvm/IR/InlineAsm.h"
#include "llvm/IR/MDBuilder.h"
#include "llvm/Transforms/Utils/BasicBlockUtils.h"

namespace sora {

namespace {

constexpr uint64_t kChunk = 4096;

bool isOrdered(llvm::CmpInst::Predicate predicate, bool isIncreasing) {
    switch (predicate) {
        case llvm::CmpInst::ICMP_NE: return true;
        case llvm::CmpInst::ICMP_SLT:
        case llvm::CmpInst::ICMP_ULT: return isIncreasing;
        case llvm::CmpInst::ICMP_SGT:
        case llvm::CmpInst::ICMP_UGT: return !isIncreasing;
        default: return false;
    }
}

llvm::Value* conceal(llvm::IRBuilder<>& builder, llvm::Value* value) {
    auto* type = llvm::FunctionType::get(value->getType(), {value->getType()}, false);
    auto* call = builder.CreateCall(type, llvm::InlineAsm::get(type, "", "=r,0", false), {value});
    call->setDoesNotAccessMemory();
    call->setDoesNotThrow();
    call->addFnAttr(llvm::Attribute::get(builder.getContext(), "gc-leaf-function"));
    return call;
}

}

void LoopPolls::collect(llvm::LoopInfo& loops, Covered isCovered) {
    for (auto* loop : loops.getLoopsInPreorder()) {
        auto trips = evolution_.getSmallConstantMaxTripCount(loop);
        if (trips && trips <= kChunk && loop->isInnermost()) continue;
        if (isCovered(*loop)) continue;
        if (analyze(*loop)) continue;
        llvm::SmallVector<llvm::BasicBlock*, 4> latches;
        loop->getLoopLatches(latches);
        latches_.insert(latches_.end(), latches.begin(), latches.end());
    }
}

bool LoopPolls::analyze(llvm::Loop& loop) {
    auto* latch = loop.getLoopLatch();
    auto* preheader = loop.getLoopPreheader();
    if (!latch || !preheader || !loop.isInnermost()) return false;
    auto* branch = llvm::dyn_cast<llvm::BranchInst>(latch->getTerminator());
    if (!branch || !branch->isConditional()) return false;
    auto* test = llvm::dyn_cast<llvm::ICmpInst>(branch->getCondition());
    if (!test || !test->hasOneUse() || !test->getOperand(0)->getType()->isIntegerTy()) return false;
    bool continuesOnTrue = branch->getSuccessor(0) == loop.getHeader();
    auto* exit = branch->getSuccessor(continuesOnTrue ? 1 : 0);
    if (exit == loop.getHeader() || loop.contains(exit)) return false;
    auto continues = continuesOnTrue ? test->getPredicate() : test->getInversePredicate();
    auto* next = test->getOperand(0);
    auto* limit = test->getOperand(1);
    if (loop.isLoopInvariant(next)) {
        std::swap(next, limit);
        continues = llvm::CmpInst::getSwappedPredicate(continues);
    }
    if (!loop.isLoopInvariant(limit)) return false;
    auto* recurrence = llvm::dyn_cast<llvm::SCEVAddRecExpr>(evolution_.getSCEV(next));
    if (!recurrence || recurrence->getLoop() != &loop || !recurrence->isAffine()) return false;
    auto steps = evolution_.getSignedRange(recurrence->getStepRecurrence(evolution_));
    bool isIncreasing = steps.getSignedMin().isStrictlyPositive();
    if (!isIncreasing && !steps.getSignedMax().isNegative()) return false;
    auto largest = isIncreasing ? steps.getSignedMax() : steps.getSignedMin().abs();
    if (largest.getActiveBits() + 13 >= largest.getBitWidth()) return false;
    auto* sum = llvm::dyn_cast<llvm::BinaryOperator>(next);
    if (!sum || sum->getOpcode() != llvm::Instruction::Add) return false;
    auto* step = sum->getOperand(1);
    auto* previous = llvm::dyn_cast<llvm::PHINode>(sum->getOperand(0));
    if (!previous || previous->getParent() != loop.getHeader()) {
        step = sum->getOperand(0);
        previous = llvm::dyn_cast<llvm::PHINode>(sum->getOperand(1));
    }
    if (!previous || previous->getParent() != loop.getHeader() || !loop.isLoopInvariant(step)) return false;
    if (!isOrdered(continues, isIncreasing)) return false;
    counted_.push_back({branch, test, next, limit, previous->getIncomingValueForBlock(preheader), loop.getHeader(), preheader, exit,
                        step, isIncreasing, continues});
    return true;
}

void LoopPolls::place() {
    for (auto& latch : counted_) divide(latch);
    for (auto* latch : latches_) poll(state_, latch->getTerminator());
}

void LoopPolls::divide(const CountedLatch& latch) {
    auto& context = latch.header->getContext();
    auto* type = latch.next->getType();
    auto* block = latch.branch->getParent();
    llvm::IRBuilder<> before(latch.preheader->getTerminator());
    auto* first = before.CreateAdd(latch.start, latch.step);
    auto* bound = llvm::PHINode::Create(type, 2, "", latch.header->begin());
    bound->addIncoming(first, latch.preheader);
    auto* check = llvm::BasicBlock::Create(context, "", block->getParent(), block->getNextNode());
    auto* again = llvm::BasicBlock::Create(context, "", block->getParent(), check->getNextNode());

    llvm::IRBuilder<> builder(latch.branch);
    builder.SetCurrentDebugLocation(latch.branch->getDebugLoc());
    auto* quick = builder.CreateICmp(latch.continues, latch.next, bound);
    auto* weights = llvm::MDBuilder(context).createLikelyBranchWeights();
    builder.CreateCondBr(quick, latch.header, check, weights);

    llvm::IRBuilder<> slow(check);
    slow.SetCurrentDebugLocation(latch.branch->getDebugLoc());
    slow.CreateCondBr(slow.CreateICmp(latch.continues, latch.next, latch.limit), again, latch.exit);

    slow.SetInsertPoint(again);
    auto* reached = conceal(slow, latch.next);
    auto* step = llvm::isa<llvm::Constant>(latch.step) ? latch.step : conceal(slow, latch.step);
    auto* chunk = slow.CreateMul(latch.isIncreasing ? step : slow.CreateNeg(step), llvm::ConstantInt::get(type, kChunk));
    auto* distance = latch.isIncreasing ? slow.CreateSub(latch.limit, reached) : slow.CreateSub(reached, latch.limit);
    auto* reach = latch.isIncreasing ? slow.CreateAdd(reached, chunk) : slow.CreateSub(reached, chunk);
    auto* following = slow.CreateSelect(slow.CreateICmpUGT(distance, chunk), reach, latch.limit);
    auto* jump = slow.CreateBr(latch.header);

    latch.exit->replacePhiUsesWith(block, check);
    for (auto& phi : latch.header->phis()) {
        if (&phi == bound) continue;
        phi.addIncoming(phi.getIncomingValueForBlock(block), again);
    }
    bound->addIncoming(bound, block);
    bound->addIncoming(following, again);
    latch.branch->eraseFromParent();
    latch.test->eraseFromParent();
    poll(state_, jump);
}

void LoopPolls::poll(ThreadState& state, llvm::Instruction* position) {
    llvm::IRBuilder<> builder(position);
    auto* rare = llvm::MDBuilder(position->getContext()).createUnlikelyBranchWeights();
    auto* waiting = llvm::SplitBlockAndInsertIfThen(state.isStopping(builder), position->getIterator(), false, rare);
    llvm::IRBuilder<> cold(waiting);
    auto callee = state.runtimeFunction("sora_poll", {}, false);
    llvm::cast<llvm::Function>(callee.getCallee())->addFnAttr(llvm::Attribute::Cold);
    cold.CreateCall(callee);
}

}
