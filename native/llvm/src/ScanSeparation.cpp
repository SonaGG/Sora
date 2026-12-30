#include "ScanSeparation.h"

#include "llvm/Analysis/LoopInfo.h"
#include "llvm/IR/Instructions.h"
#include "llvm/IR/IntrinsicInst.h"
#include "llvm/Transforms/Utils/ValueMapper.h"

namespace sora {

namespace {

constexpr unsigned kLargestTest = 16;
constexpr unsigned kLargestStep = 8;

struct Scan {
    llvm::BasicBlock* header;
    llvm::BasicBlock* latch;
};

bool isCall(const llvm::Instruction& instruction) {
    return llvm::isa<llvm::CallBase>(instruction) && !llvm::isa<llvm::IntrinsicInst>(instruction);
}

bool isCheap(const llvm::BasicBlock& block, unsigned limit) {
    unsigned count = 0;
    for (auto& instruction : block) {
        if (llvm::isa<llvm::PHINode>(instruction) || instruction.isDebugOrPseudoInst()) continue;
        if (llvm::isa<llvm::CallBase>(instruction) || instruction.mayWriteToMemory() || ++count > limit) return false;
    }
    return true;
}

bool hasCostlyBody(const llvm::Loop& loop) {
    if (!loop.isInnermost()) return true;
    return llvm::any_of(loop.blocks(), [](auto* block) { return llvm::any_of(*block, isCall); });
}

bool isUsedLocally(const Scan& scan) {
    return llvm::all_of(*scan.latch, [&](auto& instruction) {
        return llvm::all_of(instruction.users(), [&](auto* user) {
            auto* consumer = llvm::cast<llvm::Instruction>(user);
            return consumer->getParent() == scan.latch || (llvm::isa<llvm::PHINode>(consumer) && llvm::is_contained(llvm::successors(scan.latch), consumer->getParent()));
        });
    });
}

bool keepsAccumulator(const Scan& scan) {
    return llvm::any_of(scan.header->phis(), [&](auto& phi) {
        auto* merged = llvm::dyn_cast<llvm::PHINode>(phi.getIncomingValueForBlock(scan.latch));
        return merged && merged->getParent() == scan.latch && merged->getIncomingValueForBlock(scan.header) == &phi;
    });
}

std::optional<Scan> analyze(const llvm::Loop& loop) {
    Scan scan{loop.getHeader(), loop.getLoopLatch()};
    if (!scan.latch || !loop.getLoopPreheader() || scan.latch == scan.header || !loop.isLoopExiting(scan.latch)) return std::nullopt;
    auto* test = llvm::dyn_cast<llvm::BranchInst>(scan.header->getTerminator());
    auto* step = llvm::dyn_cast<llvm::BranchInst>(scan.latch->getTerminator());
    if (!test || !test->isConditional() || !step) return std::nullopt;
    bool isSkippedFirst = test->getSuccessor(0) == scan.latch;
    auto* body = test->getSuccessor(isSkippedFirst ? 1 : 0);
    if (!isSkippedFirst && test->getSuccessor(1) != scan.latch) return std::nullopt;
    if (body == scan.latch || !loop.contains(body)) return std::nullopt;
    if (!isCheap(*scan.header, kLargestTest) || !isCheap(*scan.latch, kLargestStep)) return std::nullopt;
    if (!hasCostlyBody(loop) || !keepsAccumulator(scan) || !isUsedLocally(scan)) return std::nullopt;
    return scan;
}

void separate(const Scan& scan) {
    llvm::ValueToValueMapTy values;
    auto* copy = llvm::BasicBlock::Create(scan.latch->getContext(), "", scan.latch->getParent(), scan.latch);
    for (auto& instruction : *scan.latch) {
        if (auto* phi = llvm::dyn_cast<llvm::PHINode>(&instruction)) {
            values[phi] = phi->getIncomingValueForBlock(scan.header);
            continue;
        }
        auto* duplicate = instruction.clone();
        duplicate->insertInto(copy, copy->end());
        llvm::RemapInstruction(duplicate, values, llvm::RF_NoModuleLevelChanges | llvm::RF_IgnoreMissingLocals);
        values[&instruction] = duplicate;
    }
    copy->getTerminator()->setMetadata(llvm::LLVMContext::MD_loop, nullptr);
    for (auto* successor : llvm::successors(scan.latch)) {
        for (auto& phi : successor->phis()) {
            auto* value = phi.getIncomingValueForBlock(scan.latch);
            auto known = values.find(value);
            phi.addIncoming(known == values.end() ? value : static_cast<llvm::Value*>(known->second), copy);
        }
    }
    scan.header->getTerminator()->replaceSuccessorWith(scan.latch, copy);
    scan.latch->removePredecessor(scan.header, true);
}

}

llvm::PreservedAnalyses ScanSeparationPass::run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses) {
    llvm::SmallVector<Scan, 4> scans;
    for (auto* loop : analyses.getResult<llvm::LoopAnalysis>(function).getLoopsInPreorder()) {
        if (auto scan = analyze(*loop)) scans.push_back(*scan);
    }
    for (auto& scan : scans) separate(scan);
    return scans.empty() ? llvm::PreservedAnalyses::all() : llvm::PreservedAnalyses::none();
}

}
