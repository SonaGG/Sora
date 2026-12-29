#include "FieldReuse.h"

#include "Format.h"
#include "llvm/ADT/PostOrderIterator.h"
#include "llvm/ADT/SmallPtrSet.h"
#include "llvm/Analysis/LoopInfo.h"
#include "llvm/Analysis/ValueTracking.h"
#include "llvm/IR/Dominators.h"
#include "llvm/IR/IRBuilder.h"
#include "llvm/IR/InstIterator.h"
#include "llvm/IR/IntrinsicInst.h"
#include "llvm/IR/Module.h"

namespace sora {

namespace {

using Key = std::pair<llvm::Value*, std::pair<int64_t, llvm::Type*>>;

uint32_t stabilityOf(const llvm::LoadInst& load) {
    auto* node = load.getMetadata(kStableName);
    if (!node || !load.isSimple()) return kChanging;
    return static_cast<uint32_t>(llvm::mdconst::extract<llvm::ConstantInt>(node->getOperand(0))->getZExtValue());
}

llvm::BasicBlock* nextAlways(const llvm::BasicBlock& block) {
    if (!llvm::all_of(block, [](auto& instruction) { return llvm::isGuaranteedToTransferExecutionToSuccessor(&instruction); })) return nullptr;
    return const_cast<llvm::BasicBlock*>(block.getSingleSuccessor());
}

bool runsFirst(const llvm::Instruction& instruction, const llvm::Loop& loop) {
    auto* target = instruction.getParent();
    llvm::SmallPtrSet<const llvm::BasicBlock*, 8> seen;
    for (auto* block = loop.getHeader(); block != target; block = nextAlways(*block)) {
        if (!block || !loop.contains(block) || !seen.insert(block).second) return false;
    }
    return llvm::all_of(llvm::make_range(target->begin(), instruction.getIterator()),
                        [](auto& earlier) { return llvm::isGuaranteedToTransferExecutionToSuccessor(&earlier); });
}

class FieldReuse {
public:
    FieldReuse(llvm::Function& function, llvm::FunctionAnalysisManager& analyses)
        : function_(function), layout_(function.getDataLayout()), decode_(function.getParent()->getFunction(kDecodeName)),
          loops_(analyses.getResult<llvm::LoopAnalysis>(function)), dominators_(analyses.getResult<llvm::DominatorTreeAnalysis>(function)) {}

    bool run() {
        for (auto* block : llvm::ReversePostOrderTraversal<llvm::Function*>(&function_)) {
            for (auto& instruction : llvm::make_early_inc_range(*block)) {
                if (auto* load = llvm::dyn_cast<llvm::LoadInst>(&instruction)) visit(*load);
                else if (auto* call = llvm::dyn_cast<llvm::CallInst>(&instruction); call && decode_ && call->getCalledFunction() == decode_) {
                    reuse(*call, {call->getArgOperand(0), {0, call->getType()}});
                }
            }
        }
        return isChanged_;
    }

private:
    void visit(llvm::LoadInst& load) {
        auto stability = stabilityOf(load);
        if (stability == kChanging) return;
        llvm::APInt distance(64, 0);
        auto* holder = load.getPointerOperand()->stripAndAccumulateConstantOffsets(layout_, distance, true);
        auto offset = distance.getSExtValue();
        if (offset == 0 || isLocal(*holder) || (stability == kInitialized && isWritten(load, offset))) return;
        Key key{const_cast<llvm::Value*>(holder), {offset, load.getType()}};
        if (reuse(load, key) || stability != kConstructed) return;
        if (auto* position = earliest(load, *key.first)) hoist(load, key, *position);
    }

    bool reuse(llvm::Instruction& instruction, const Key& key) {
        auto& earlier = known_[key];
        for (auto* candidate : earlier) {
            if (!dominators_.dominates(candidate, &instruction)) continue;
            instruction.replaceAllUsesWith(candidate);
            instruction.eraseFromParent();
            return isChanged_ = true;
        }
        earlier.push_back(&instruction);
        return false;
    }

    llvm::Instruction* earliest(llvm::LoadInst& load, const llvm::Value& holder) const {
        llvm::Instruction* position = nullptr;
        for (auto* loop = loops_.getLoopFor(load.getParent()); loop && loop->isLoopInvariant(&holder); loop = loop->getParentLoop()) {
            auto* preheader = loop->getLoopPreheader();
            if (!preheader || !runsFirst(position ? *position : load, *loop)) break;
            position = preheader->getTerminator();
        }
        return position;
    }

    void hoist(llvm::LoadInst& load, const Key& key, llvm::Instruction& position) {
        llvm::IRBuilder<> builder(&position);
        auto* holder = builder.CreateAddrSpaceCast(key.first, load.getPointerOperandType());
        load.setOperand(0, builder.CreateInBoundsPtrAdd(holder, builder.getInt64(key.second.first)));
        load.moveBefore(position.getIterator());
        isChanged_ = true;
    }

    static bool isLocal(const llvm::Value& holder) {
        llvm::SmallVector<const llvm::Value*, 4> objects;
        llvm::getUnderlyingObjects(&holder, objects);
        return llvm::any_of(objects, [](auto* object) { return llvm::isa<llvm::AllocaInst>(object); });
    }

    bool isWritten(const llvm::LoadInst& load, int64_t offset) {
        if (!isScanned_) scan();
        auto* tag = load.getMetadata(llvm::LLVMContext::MD_tbaa);
        return changesUnknown_ || (!tag && !offsets_.empty()) || written_.contains(tag) || offsets_.contains(offset);
    }

    void scan() {
        isScanned_ = true;
        for (auto& instruction : llvm::instructions(function_)) {
            if (auto* call = llvm::dyn_cast<llvm::CallBase>(&instruction)) {
                auto* callee = call->getCalledFunction();
                changesUnknown_ |= llvm::isa<llvm::MemIntrinsic>(call) || (callee && callee->getName() == kEndInitializationName);
            }
            auto* store = llvm::dyn_cast<llvm::StoreInst>(&instruction);
            if (!store) continue;
            llvm::APInt distance(64, 0);
            store->getPointerOperand()->stripAndAccumulateConstantOffsets(layout_, distance, true);
            offsets_.insert(distance.getSExtValue());
            if (auto* tag = store->getMetadata(llvm::LLVMContext::MD_tbaa)) written_.insert(tag);
            else changesUnknown_ = true;
        }
    }

    llvm::Function& function_;
    const llvm::DataLayout& layout_;
    llvm::Function* decode_;
    llvm::LoopInfo& loops_;
    llvm::DominatorTree& dominators_;
    llvm::DenseMap<Key, llvm::SmallVector<llvm::Instruction*, 2>> known_;
    llvm::SmallPtrSet<const llvm::MDNode*, 16> written_;
    llvm::SmallDenseSet<int64_t, 16> offsets_;
    bool changesUnknown_ = false;
    bool isScanned_ = false;
    bool isChanged_ = false;
};

}

bool reuseFields(llvm::Function& function, llvm::FunctionAnalysisManager& analyses) {
    bool isStable = llvm::any_of(llvm::instructions(function), [](auto& instruction) {
        auto* load = llvm::dyn_cast<llvm::LoadInst>(&instruction);
        return load && stabilityOf(*load) != kChanging;
    });
    return isStable && FieldReuse(function, analyses).run();
}

}
