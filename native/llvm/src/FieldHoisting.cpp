#include "FieldHoisting.h"

#include <map>

#include "Format.h"
#include "llvm/Analysis/AliasAnalysis.h"
#include "llvm/Analysis/LoopInfo.h"
#include "llvm/IR/Dominators.h"
#include "llvm/IR/IRBuilder.h"
#include "llvm/IR/InstIterator.h"

namespace sora {

namespace {

struct Place {
    llvm::Value* holder;
    int64_t offset;
    int64_t end;
};

std::optional<Place> placeOf(llvm::Instruction& instruction) {
    auto* address = llvm::getLoadStorePointerOperand(&instruction);
    if (!address || address->getType()->getPointerAddressSpace() != kManagedAddressSpace) return std::nullopt;
    auto& layout = instruction.getDataLayout();
    llvm::APInt distance(64, 0);
    auto* holder = address->stripAndAccumulateConstantOffsets(layout, distance, true);
    auto offset = distance.getSExtValue();
    auto size = layout.getTypeStoreSize(llvm::getLoadStoreType(&instruction)).getFixedValue();
    return Place{holder, offset, offset + static_cast<int64_t>(size)};
}

class FieldHoisting {
public:
    FieldHoisting(llvm::Function& function, llvm::FunctionAnalysisManager& analyses)
        : function_(function), aliases_(analyses.getResult<llvm::AAManager>(function)),
          loops_(analyses.getResult<llvm::LoopAnalysis>(function)), dominators_(analyses.getResult<llvm::DominatorTreeAnalysis>(function)) {}

    bool run() {
        llvm::SmallVector<std::pair<llvm::LoadInst*, Place>, 16> loads;
        for (auto& instruction : llvm::instructions(function_)) {
            auto place = placeOf(instruction);
            if (!place) continue;
            accesses_[place->holder].push_back({&instruction, place->end});
            auto* load = llvm::dyn_cast<llvm::LoadInst>(&instruction);
            if (load && load->isSimple() && place->offset > 0 && loops_.getLoopFor(load->getParent())) loads.push_back({load, *place});
        }
        for (auto& [load, place] : loads) {
            if (auto* position = earliest(*load, place)) hoist(*load, place, *position);
        }
        return isChanged_;
    }

private:
    llvm::Instruction* earliest(llvm::LoadInst& load, const Place& place) {
        llvm::Instruction* position = nullptr;
        for (auto* loop = loops_.getLoopFor(load.getParent()); loop && loop->isLoopInvariant(place.holder); loop = loop->getParentLoop()) {
            auto* preheader = loop->getLoopPreheader();
            if (!preheader || !isReadable(place, *preheader->getTerminator()) || isWritten(load, *loop)) break;
            position = preheader->getTerminator();
        }
        return position;
    }

    bool isReadable(const Place& place, const llvm::Instruction& position) const {
        return llvm::any_of(accesses_.find(place.holder)->second,
                            [&](auto& access) { return access.second >= place.end && dominators_.dominates(access.first, &position); });
    }

    bool isWritten(llvm::LoadInst& load, llvm::Loop& loop) {
        auto location = llvm::MemoryLocation::get(&load);
        auto [writes, isNew] = writes_.try_emplace(&loop);
        if (isNew) {
            for (auto* block : loop.blocks()) {
                for (auto& instruction : *block) {
                    if (instruction.mayWriteToMemory()) writes->second.push_back(&instruction);
                }
            }
        }
        return llvm::any_of(writes->second, [&](auto* write) { return llvm::isModSet(aliases_.getModRefInfo(write, location)); });
    }

    void hoist(llvm::LoadInst& load, const Place& place, llvm::Instruction& position) {
        auto& hoisted = hoisted_[{&position, place.holder, place.offset, load.getType()}];
        if (!hoisted) {
            llvm::IRBuilder<> builder(&position);
            auto* holder = builder.CreateAddrSpaceCast(place.holder, load.getPointerOperandType());
            hoisted = builder.CreateAlignedLoad(load.getType(), builder.CreateInBoundsPtrAdd(holder, builder.getInt64(place.offset)), load.getAlign());
            hoisted->setMetadata(llvm::LLVMContext::MD_tbaa, load.getMetadata(llvm::LLVMContext::MD_tbaa));
            hoisted->setDebugLoc(load.getDebugLoc());
            accesses_[place.holder].push_back({hoisted, place.end});
        }
        auto& accesses = accesses_[place.holder];
        llvm::erase_if(accesses, [&](auto& access) { return access.first == &load; });
        load.replaceAllUsesWith(hoisted);
        load.eraseFromParent();
        isChanged_ = true;
    }

    llvm::Function& function_;
    llvm::AAResults& aliases_;
    llvm::LoopInfo& loops_;
    llvm::DominatorTree& dominators_;
    llvm::DenseMap<llvm::Value*, llvm::SmallVector<std::pair<llvm::Instruction*, int64_t>, 4>> accesses_;
    llvm::DenseMap<llvm::Loop*, llvm::SmallVector<llvm::Instruction*, 8>> writes_;
    std::map<std::tuple<llvm::Instruction*, llvm::Value*, int64_t, llvm::Type*>, llvm::LoadInst*> hoisted_;
    bool isChanged_ = false;
};

}

llvm::PreservedAnalyses FieldHoistingPass::run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses) {
    if (analyses.getResult<llvm::LoopAnalysis>(function).empty()) return llvm::PreservedAnalyses::all();
    if (!FieldHoisting(function, analyses).run()) return llvm::PreservedAnalyses::all();
    llvm::PreservedAnalyses preserved;
    preserved.preserveSet<llvm::CFGAnalyses>();
    return preserved;
}

}
