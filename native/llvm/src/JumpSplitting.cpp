#include "JumpSplitting.h"

#include "llvm/Analysis/LoopInfo.h"
#include "llvm/Analysis/ScalarEvolution.h"
#include "llvm/IR/IRBuilder.h"
#include "llvm/IR/MDBuilder.h"
#include "llvm/IR/PatternMatch.h"

namespace sora {

namespace {

using namespace llvm::PatternMatch;

struct JumpingLoop {
    llvm::BranchInst* branch;
    llvm::PHINode* counter;
    llvm::Instruction* step;
    llvm::Value* next;
    llvm::Value* place;
    llvm::Value* limit;
    llvm::BasicBlock* header;
    llvm::BasicBlock* preheader;
    llvm::BasicBlock* exit;
    bool isGuarded;
};

llvm::SelectInst* selectionIn(llvm::Value* next) {
    if (auto* whole = llvm::dyn_cast<llvm::SelectInst>(next)) return whole;
    auto* sum = llvm::dyn_cast<llvm::BinaryOperator>(next);
    if (!sum || sum->getOpcode() != llvm::Instruction::Add) return nullptr;
    for (auto* operand : sum->operand_values()) {
        if (auto* part = llvm::dyn_cast<llvm::SelectInst>(operand)) return part;
        llvm::Value* left;
        llvm::Value* right;
        if (!match(operand, m_Add(m_Value(left), m_Value(right)))) continue;
        if (auto* part = llvm::dyn_cast<llvm::SelectInst>(left)) return part;
        if (auto* part = llvm::dyn_cast<llvm::SelectInst>(right)) return part;
    }
    return nullptr;
}

bool isPlainStep(llvm::Value* next, llvm::SelectInst& selection, llvm::Value* usual, llvm::PHINode& counter, llvm::Value* step) {
    if (next == &selection) return usual == step;
    if (!match(usual, m_Zero())) return false;
    auto* chosen = &selection;
    return match(next, m_c_Add(m_Specific(step), m_Specific(chosen))) ||
           match(next, m_Add(m_c_Add(m_Specific(&counter), m_Specific(chosen)), m_One())) ||
           match(next, m_c_Add(m_Specific(&counter), m_Add(m_Specific(chosen), m_One())));
}

std::optional<JumpingLoop> analyze(llvm::Loop& loop, llvm::ScalarEvolution& evolution) {
    auto* latch = loop.getLoopLatch();
    auto* preheader = loop.getLoopPreheader();
    auto* header = loop.getHeader();
    if (!latch || !preheader || !loop.isInnermost()) return std::nullopt;
    auto* branch = llvm::dyn_cast<llvm::BranchInst>(latch->getTerminator());
    if (!branch || !branch->isConditional()) return std::nullopt;
    auto* test = llvm::dyn_cast<llvm::ICmpInst>(branch->getCondition());
    if (!test) return std::nullopt;
    bool continuesOnTrue = branch->getSuccessor(0) == header;
    auto* exit = branch->getSuccessor(continuesOnTrue ? 1 : 0);
    if (loop.contains(exit)) return std::nullopt;
    auto continues = continuesOnTrue ? test->getPredicate() : test->getInversePredicate();
    auto* next = test->getOperand(0);
    auto* limit = test->getOperand(1);
    if (loop.isLoopInvariant(next)) {
        std::swap(next, limit);
        continues = llvm::CmpInst::getSwappedPredicate(continues);
    }
    if (continues != llvm::CmpInst::ICMP_SLT || !loop.isLoopInvariant(limit)) return std::nullopt;
    auto* selection = selectionIn(next);
    if (!selection || !loop.contains(selection)) return std::nullopt;
    auto* arrival = llvm::dyn_cast<llvm::ICmpInst>(selection->getCondition());
    if (!arrival || !arrival->isEquality()) return std::nullopt;
    auto* step = arrival->getOperand(0);
    auto* place = arrival->getOperand(1);
    if (loop.isLoopInvariant(step)) std::swap(step, place);
    auto* usual = arrival->getPredicate() == llvm::CmpInst::ICMP_EQ ? selection->getFalseValue() : selection->getTrueValue();
    llvm::Value* origin;
    if (!loop.isLoopInvariant(place) || !match(step, m_Add(m_Value(origin), m_One()))) return std::nullopt;
    auto* counter = llvm::dyn_cast<llvm::PHINode>(origin);
    if (!counter || counter->getParent() != header || counter->getIncomingValueForBlock(latch) != next) return std::nullopt;
    if (!isPlainStep(next, *selection, usual, *counter, step)) return std::nullopt;
    auto* start = counter->getIncomingValueForBlock(preheader);
    bool isGuarded = evolution.isLoopEntryGuardedByCond(&loop, llvm::CmpInst::ICMP_SLT, evolution.getSCEV(start), evolution.getSCEV(limit));
    return JumpingLoop{branch, counter, llvm::cast<llvm::Instruction>(step), next, place, limit, header, preheader, exit, isGuarded};
}

llvm::Value* boundAfter(llvm::IRBuilder<>& builder, const JumpingLoop& loop, llvm::Value* start, bool isGuarded) {
    auto* nearest = builder.CreateBinaryIntrinsic(llvm::Intrinsic::smin, loop.place, loop.limit);
    auto* bound = builder.CreateSelect(builder.CreateICmpSLT(start, loop.place), nearest, loop.limit);
    if (isGuarded) return bound;
    auto* type = llvm::cast<llvm::IntegerType>(start->getType());
    auto* lowest = llvm::ConstantInt::get(type, llvm::APInt::getSignedMinValue(type->getBitWidth()));
    return builder.CreateSelect(builder.CreateICmpSLT(start, loop.limit), bound, lowest);
}

void split(const JumpingLoop& loop) {
    auto& context = loop.header->getContext();
    auto* latch = loop.branch->getParent();
    llvm::IRBuilder<> before(loop.preheader->getTerminator());
    auto* first = boundAfter(before, loop, loop.counter->getIncomingValueForBlock(loop.preheader), loop.isGuarded);
    auto* bound = llvm::PHINode::Create(first->getType(), 3, "", loop.header->begin());
    auto* check = llvm::BasicBlock::Create(context, "", latch->getParent(), latch->getNextNode());
    auto* again = llvm::BasicBlock::Create(context, "", latch->getParent(), check->getNextNode());

    llvm::IRBuilder<> builder(loop.branch);
    builder.CreateCondBr(builder.CreateICmpSLT(loop.step, bound), loop.header, check, llvm::MDBuilder(context).createLikelyBranchWeights());
    llvm::IRBuilder<> slow(check);
    slow.SetCurrentDebugLocation(loop.branch->getDebugLoc());
    slow.CreateCondBr(slow.CreateICmpSLT(loop.next, loop.limit), again, loop.exit);
    slow.SetInsertPoint(again);
    auto* following = boundAfter(slow, loop, loop.next, true);
    slow.CreateBr(loop.header);

    loop.exit->replacePhiUsesWith(latch, check);
    for (auto& phi : loop.header->phis()) {
        if (&phi != bound) phi.addIncoming(phi.getIncomingValueForBlock(latch), again);
    }
    loop.counter->setIncomingValueForBlock(latch, loop.step);
    bound->addIncoming(first, loop.preheader);
    bound->addIncoming(bound, latch);
    bound->addIncoming(following, again);
    loop.branch->eraseFromParent();
}

}

llvm::PreservedAnalyses JumpSplittingPass::run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses) {
    auto& evolution = analyses.getResult<llvm::ScalarEvolutionAnalysis>(function);
    llvm::SmallVector<JumpingLoop, 2> found;
    for (auto* loop : analyses.getResult<llvm::LoopAnalysis>(function).getLoopsInPreorder()) {
        if (auto jumping = analyze(*loop, evolution)) found.push_back(*jumping);
    }
    for (auto& loop : found) split(loop);
    return found.empty() ? llvm::PreservedAnalyses::all() : llvm::PreservedAnalyses::none();
}

}
