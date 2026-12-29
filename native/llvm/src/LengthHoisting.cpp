#include "LengthHoisting.h"

#include "AliasGroups.h"
#include "FieldReuse.h"
#include "Format.h"
#include "llvm/ADT/PostOrderIterator.h"
#include "llvm/Analysis/LoopInfo.h"
#include "llvm/IR/Dominators.h"
#include "llvm/IR/IRBuilder.h"
#include "llvm/IR/Module.h"
#include "llvm/Transforms/InstCombine/InstCombine.h"
#include "llvm/Transforms/Scalar/EarlyCSE.h"
#include "llvm/Transforms/Scalar/SimplifyCFG.h"
#include "llvm/Transforms/Utils/LoopSimplify.h"

namespace sora {

namespace {

llvm::Value* measuredArray(const llvm::LoadInst& load) {
    if (!load.isSimple() || !belongsTo(load, kLengthGroup)) return nullptr;
    llvm::APInt offset(64, 0);
    auto* array = load.getPointerOperand()->stripAndAccumulateConstantOffsets(load.getDataLayout(), offset, true);
    return offset == kLengthOffset ? const_cast<llvm::Value*>(array) : nullptr;
}

llvm::Constant* emptyArray(llvm::Module& module) {
    if (auto* known = module.getNamedGlobal(kEmptyName)) return known;
    auto* type = llvm::ArrayType::get(llvm::Type::getInt64Ty(module.getContext()), 2);
    auto* array = new llvm::GlobalVariable(module, type, true, llvm::GlobalValue::PrivateLinkage, llvm::Constant::getNullValue(type),
                                           kEmptyName, nullptr, llvm::GlobalValue::NotThreadLocal, kManagedAddressSpace);
    array->setAlignment(llvm::Align(8));
    return array;
}

llvm::BasicBlock* outermostPreheader(llvm::Loop* loop, const llvm::Value* array) {
    llvm::BasicBlock* target = nullptr;
    for (; loop && loop->isLoopInvariant(array); loop = loop->getParentLoop()) {
        if (auto* preheader = loop->getLoopPreheader()) target = preheader;
    }
    return target;
}

llvm::LoadInst* measure(llvm::LoadInst& load, llvm::Value* array, llvm::Instruction* position) {
    llvm::IRBuilder<> builder(position);
    builder.SetCurrentDebugLocation(load.getDebugLoc());
    auto* safe = builder.CreateSelect(builder.CreateIsNull(array), emptyArray(*load.getModule()), array);
    auto* length = builder.CreateAlignedLoad(load.getType(), builder.CreateConstInBoundsGEP1_64(builder.getInt8Ty(), safe, kLengthOffset),
                                             load.getAlign());
    length->setMetadata(llvm::LLVMContext::MD_tbaa, load.getMetadata(llvm::LLVMContext::MD_tbaa));
    length->setMetadata(llvm::LLVMContext::MD_range, load.getMetadata(llvm::LLVMContext::MD_range));
    return length;
}

void simplify(llvm::Function& function, llvm::FunctionAnalysisManager& analyses) {
    analyses.invalidate(function, llvm::PreservedAnalyses::none());
    llvm::FunctionPassManager cleanup;
    cleanup.addPass(llvm::EarlyCSEPass(true));
    cleanup.addPass(llvm::InstCombinePass());
    cleanup.addPass(llvm::SimplifyCFGPass());
    cleanup.addPass(llvm::LoopSimplifyPass());
    cleanup.run(function, analyses);
    analyses.invalidate(function, llvm::PreservedAnalyses::none());
}

}

llvm::PreservedAnalyses LengthHoistingPass::run(llvm::Function& function, llvm::FunctionAnalysisManager& analyses) {
    bool changed = reuseFields(function, analyses);
    if (changed) simplify(function, analyses);
    auto& loops = analyses.getResult<llvm::LoopAnalysis>(function);
    auto& dominators = analyses.getResult<llvm::DominatorTreeAnalysis>(function);
    if (loops.empty()) return changed ? llvm::PreservedAnalyses::none() : llvm::PreservedAnalyses::all();
    llvm::DenseMap<llvm::Value*, llvm::SmallVector<llvm::LoadInst*, 2>> known;
    for (auto* block : llvm::ReversePostOrderTraversal<llvm::Function*>(&function)) {
        for (auto& instruction : llvm::make_early_inc_range(*block)) {
            auto* load = llvm::dyn_cast<llvm::LoadInst>(&instruction);
            auto* array = load ? measuredArray(*load) : nullptr;
            if (!array) continue;
            auto& lengths = known[array];
            auto* previous = llvm::find_if(lengths, [&](auto* length) { return dominators.dominates(length, load); });
            llvm::LoadInst* length = previous == lengths.end() ? nullptr : *previous;
            if (!length) {
                if (auto* preheader = outermostPreheader(loops.getLoopFor(block), array)) {
                    length = measure(*load, array, preheader->getTerminator());
                }
                lengths.push_back(length ? length : load);
            }
            if (!length) continue;
            load->replaceAllUsesWith(length);
            load->eraseFromParent();
            changed = true;
        }
    }
    return changed ? llvm::PreservedAnalyses::none() : llvm::PreservedAnalyses::all();
}

}
