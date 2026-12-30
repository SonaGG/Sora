#include "Allocations.h"

#include <map>

#include "CachedBoxes.h"
#include "Contexts.h"
#include "EscapeQueries.h"
#include "Format.h"
#include "PartialObject.h"
#include "llvm/Analysis/BlockFrequencyInfo.h"
#include "llvm/ADT/SmallPtrSet.h"
#include "llvm/IR/Dominators.h"
#include "llvm/IR/IRBuilder.h"
#include "llvm/IR/InstIterator.h"
#include "llvm/Transforms/InstCombine/InstCombine.h"
#include "llvm/Transforms/Scalar/EarlyCSE.h"
#include "llvm/Transforms/Scalar/SimplifyCFG.h"
#include "llvm/Transforms/Utils/Local.h"
#include "llvm/Transforms/Utils/PromoteMemToReg.h"

namespace sora {

namespace {

constexpr int64_t kTypeOffset = 0;
constexpr int64_t kStateOffset = 4;
constexpr int64_t kFirstField = 8;

struct Access {
    llvm::Instruction* instruction;
    int64_t offset;
};

struct Field {
    llvm::Type* type;
    llvm::AllocaInst* slot = nullptr;
};

class LocalObject {
public:
    explicit LocalObject(llvm::CallInst& allocation) : allocation_(allocation), layout_(allocation.getDataLayout()) {}

    bool collect() {
        llvm::SmallVector<Access, 16> pending{{&allocation_, 0}};
        while (!pending.empty()) {
            auto [value, offset] = pending.pop_back_val();
            derived_.push_back(value);
            for (auto& use : value->uses()) {
                auto* user = llvm::cast<llvm::Instruction>(use.getUser());
                if (auto* address = llvm::dyn_cast<llvm::GetElementPtrInst>(user)) {
                    llvm::APInt distance(layout_.getIndexTypeSizeInBits(address->getType()), 0);
                    if (!address->accumulateConstantOffset(layout_, distance)) return false;
                    pending.push_back({address, offset + distance.getSExtValue()});
                } else if (isCallTo(*user, kEncodeName)) {
                    pending.push_back({user, offset});
                } else if (!add(*user, use, offset)) {
                    return false;
                }
            }
        }
        return areFieldsApart();
    }

    void replace(llvm::SmallVectorImpl<llvm::AllocaInst*>& slots) {
        llvm::IRBuilder<> entry(&*allocation_.getFunction()->getEntryBlock().getFirstInsertionPt());
        llvm::IRBuilder<> start(&allocation_);
        for (auto& [offset, field] : fields_) {
            field.slot = entry.CreateAlloca(field.type);
            start.CreateStore(llvm::Constant::getNullValue(field.type), field.slot);
            slots.push_back(field.slot);
        }
        for (auto [instruction, offset] : accesses_) rewrite(*instruction, offset);
        for (auto* comparison : comparisons_) {
            bool isEqual = comparison->getOperand(0) == comparison->getOperand(1);
            bool result = comparison->getPredicate() == llvm::CmpInst::ICMP_EQ ? isEqual : !isEqual;
            comparison->replaceAllUsesWith(llvm::ConstantInt::getBool(comparison->getType(), result));
            comparison->eraseFromParent();
        }
        for (auto* log : logs_) log->eraseFromParent();
        for (auto* value : llvm::reverse(derived_)) {
            value->replaceAllUsesWith(llvm::PoisonValue::get(value->getType()));
            value->eraseFromParent();
        }
    }

private:
    bool add(llvm::Instruction& user, const llvm::Use& use, int64_t offset) {
        if (auto* load = llvm::dyn_cast<llvm::LoadInst>(&user)) return !load->isVolatile() && addAccess(user, load->getType(), offset);
        if (auto* store = llvm::dyn_cast<llvm::StoreInst>(&user)) {
            if (store->isVolatile() || use.getOperandNo() != store->getPointerOperandIndex()) return false;
            return offset >= kFirstField && addAccess(user, store->getValueOperand()->getType(), offset);
        }
        if (auto* comparison = llvm::dyn_cast<llvm::ICmpInst>(&user)) {
            if (!comparison->isEquality() || offset != 0) return false;
            comparisons_.insert(comparison);
            return true;
        }
        bool isLog = isCallTo(user, kRememberName) || isCallTo(user, kRememberElementName) || isCallTo(user, kReclaimName);
        if (!isLog || use.getOperandNo() != 0) return false;
        logs_.push_back(&user);
        return true;
    }

    bool addAccess(llvm::Instruction& user, llvm::Type* type, int64_t offset) {
        accesses_.push_back({&user, offset});
        if (offset < kFirstField) return type->isIntegerTy(32) && (offset == kTypeOffset || offset == kStateOffset);
        auto [field, isNew] = fields_.try_emplace(offset, Field{type});
        return isNew || field->second.type == type;
    }

    bool areFieldsApart() const {
        int64_t end = kFirstField;
        for (auto& [offset, field] : fields_) {
            if (offset < end) return false;
            end = offset + static_cast<int64_t>(layout_.getTypeStoreSize(field.type).getFixedValue());
        }
        return true;
    }

    void rewrite(llvm::Instruction& instruction, int64_t offset) {
        llvm::IRBuilder<> builder(&instruction);
        if (auto* store = llvm::dyn_cast<llvm::StoreInst>(&instruction)) {
            builder.CreateStore(store->getValueOperand(), fields_.find(offset)->second.slot);
        } else {
            llvm::Value* value = nullptr;
            if (offset == kTypeOffset) value = builder.CreatePtrToInt(allocation_.getArgOperand(0), instruction.getType());
            else if (offset == kStateOffset) value = builder.getInt32(0);
            else value = builder.CreateLoad(instruction.getType(), fields_.find(offset)->second.slot);
            instruction.replaceAllUsesWith(value);
        }
        instruction.eraseFromParent();
    }

    llvm::CallInst& allocation_;
    const llvm::DataLayout& layout_;
    std::map<int64_t, Field> fields_;
    llvm::SmallVector<Access, 16> accesses_;
    llvm::SmallSetVector<llvm::ICmpInst*, 4> comparisons_;
    llvm::SmallVector<llvm::Instruction*, 4> logs_;
    llvm::SmallVector<llvm::Instruction*, 8> derived_;
};

bool joinConversions(llvm::Function& function) {
    llvm::SmallVector<llvm::WeakTrackingVH, 16> replaced;
    for (auto& instruction : llvm::instructions(function)) {
        if (!isCallTo(instruction, kDecodeName) || !isCallTo(*instruction.getOperand(0), kEncodeName)) continue;
        instruction.replaceAllUsesWith(llvm::cast<llvm::CallInst>(instruction.getOperand(0))->getArgOperand(0));
        replaced.push_back(&instruction);
    }
    bool isChanged = !replaced.empty();
    llvm::RecursivelyDeleteTriviallyDeadInstructions(replaced);
    return isChanged;
}

bool knowTypes(llvm::CallInst& allocation) {
    bool isChanged = false;
    for (auto* user : llvm::make_early_inc_range(allocation.users())) {
        auto* load = llvm::dyn_cast<llvm::LoadInst>(user);
        if (!load || !load->getType()->isIntegerTy(32)) continue;
        load->replaceAllUsesWith(llvm::IRBuilder<>(load).CreatePtrToInt(allocation.getArgOperand(0), load->getType()));
        load->eraseFromParent();
        isChanged = true;
    }
    return isChanged;
}

bool replaceObjects(llvm::Function& function, llvm::DominatorTree& dominators) {
    llvm::SmallVector<llvm::CallInst*, 8> allocations;
    for (auto& instruction : llvm::instructions(function)) {
        if (isCallTo(instruction, kNewName)) allocations.push_back(llvm::cast<llvm::CallInst>(&instruction));
    }
    llvm::SmallVector<llvm::AllocaInst*, 16> slots;
    bool isChanged = false;
    for (auto* allocation : allocations) {
        LocalObject object(*allocation);
        if (!object.collect()) {
            isChanged |= knowTypes(*allocation);
            continue;
        }
        object.replace(slots);
        isChanged = true;
    }
    if (!slots.empty()) llvm::PromoteMemToReg(slots, dominators);
    return isChanged;
}

bool delayObjects(llvm::Function& function, llvm::FunctionAnalysisManager& analyses) {
    llvm::SmallVector<llvm::CallInst*, 8> allocations;
    for (auto& instruction : llvm::instructions(function)) {
        if (isCallTo(instruction, kNewName)) allocations.push_back(llvm::cast<llvm::CallInst>(&instruction));
    }
    if (allocations.empty()) return false;
    auto& frequencies = analyses.getResult<llvm::BlockFrequencyAnalysis>(function);
    auto& dominators = analyses.getResult<llvm::DominatorTreeAnalysis>(function);
    bool isChanged = false;
    for (auto* allocation : allocations) {
        PartialObject object(*allocation, dominators);
        if (!object.isWorthDelaying(frequencies)) continue;
        llvm::SmallVector<llvm::AllocaInst*, 16> slots;
        object.delay(slots);
        llvm::PromoteMemToReg(slots, dominators);
        isChanged = true;
    }
    return isChanged;
}

llvm::PreservedAnalyses cfgPreserved() {
    llvm::PreservedAnalyses preserved;
    preserved.preserveSet<llvm::CFGAnalyses>();
    return preserved;
}

}

llvm::PreservedAnalyses ScalarReplacementPass::run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses) {
    bool isRead = readCachedBoxes(function);
    auto* allocation = function.getParent()->getFunction(kNewName);
    if (!allocation || allocation->use_empty()) return isRead ? cfgPreserved() : llvm::PreservedAnalyses::all();
    bool isChanged = separateChoices(function) || isRead;
    if (isChanged) analyses.invalidate(function, llvm::PreservedAnalyses::none());
    for (bool isActive = true; isActive;) {
        bool isJoined = joinConversions(function) | joinAllocations(function) | forwardContexts(function);
        bool isReplaced = replaceObjects(function, analyses.getResult<llvm::DominatorTreeAnalysis>(function));
        if (!isReplaced) isReplaced = delayObjects(function, analyses);
        if (isJoined || isReplaced) analyses.invalidate(function, cfgPreserved());
        isActive = isReplaced;
        isChanged |= isActive || isJoined;
    }
    isChanged |= confirmEscapes(function);
    if (!isChanged) return llvm::PreservedAnalyses::all();
    analyses.invalidate(function, llvm::PreservedAnalyses::none());
    llvm::FunctionPassManager cleanup;
    cleanup.addPass(llvm::EarlyCSEPass(true));
    cleanup.addPass(llvm::InstCombinePass());
    cleanup.addPass(llvm::SimplifyCFGPass());
    cleanup.run(function, analyses);
    return llvm::PreservedAnalyses::none();
}

}
