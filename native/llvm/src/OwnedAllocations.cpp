#include "OwnedAllocations.h"

#include "Format.h"
#include "ImageAddresses.h"
#include "llvm/IR/MDBuilder.h"
#include "llvm/Transforms/Utils/BasicBlockUtils.h"

namespace sora {

namespace {

constexpr char kOwn[] = "sora_own";
constexpr unsigned kReferenceShift = 3;
constexpr unsigned kState = 4;
constexpr unsigned kNext = 8;
constexpr uint32_t kOwnedState = 8;
constexpr uint64_t kCount = uint64_t{1} << 32;
constexpr uint64_t kFullCount = 64 * kCount;
const llvm::Align kAlignment(8);

llvm::CallInst* callOwn(llvm::IRBuilder<>& builder, llvm::CallInst& call) {
    auto& context = call.getContext();
    auto* type = llvm::FunctionType::get(call.getType(), {builder.getPtrTy()}, false);
    auto* created = builder.CreateCall(call.getModule()->getOrInsertFunction(kOwn, type), {call.getArgOperand(0)});
    created->setDebugLoc(call.getDebugLoc());
    created->setDoesNotThrow();
    created->setMemoryEffects(llvm::MemoryEffects::inaccessibleMemOnly());
    for (auto attribute : {llvm::Attribute::NoAlias, llvm::Attribute::NonNull}) created->addRetAttr(attribute);
    created->addRetAttr(llvm::Attribute::getWithAlignment(context, kAlignment));
    return created;
}

llvm::Value* part(llvm::IRBuilder<>& builder, llvm::Value* object, unsigned offset) {
    return builder.CreateConstInBoundsGEP1_32(builder.getInt8Ty(), object, offset);
}

}

OwnedAllocations::OwnedAllocations(llvm::Module& module) : state_(module), base_(referenceBase(module)) {}

void OwnedAllocations::allocate(llvm::CallInst& call) {
    auto size = llvm::cast<llvm::ConstantInt>(call.getArgOperand(1))->getZExtValue();
    llvm::IRBuilder<> builder(&call);
    llvm::Value* result;
    if (size > kLargestInline) {
        result = callOwn(builder, call);
    } else {
        auto* source = slot(builder, size);
        auto* cells = builder.CreateAlignedLoad(builder.getInt64Ty(), source, kAlignment);
        llvm::Instruction* slow = nullptr;
        llvm::Instruction* fast = nullptr;
        auto* rare = llvm::MDBuilder(call.getContext()).createUnlikelyBranchWeights();
        llvm::SplitBlockAndInsertIfThenElse(builder.CreateIsNull(cells), &call, &slow, &fast, rare);
        builder.SetInsertPoint(fast);
        auto* taken = take(builder, call, source, cells, size);
        builder.SetInsertPoint(slow);
        auto* created = callOwn(builder, call);
        builder.SetInsertPoint(&call);
        auto* merged = builder.CreatePHI(call.getType(), 2);
        merged->addIncoming(taken, fast->getParent());
        merged->addIncoming(created, slow->getParent());
        result = merged;
    }
    call.replaceAllUsesWith(result);
    call.eraseFromParent();
}

llvm::Value* OwnedAllocations::take(llvm::IRBuilder<>& builder, llvm::CallInst& call, llvm::Value* slot, llvm::Value* cells, uint64_t size) {
    auto* address = builder.CreateShl(builder.CreateAnd(cells, UINT32_MAX), kReferenceShift);
    auto* object = builder.CreateIntToPtr(base_ ? builder.CreateOr(address, base_) : address, call.getType());
    auto* fields = part(builder, object, kNext);
    builder.CreateAlignedStore(builder.CreateAlignedLoad(builder.getInt64Ty(), fields, kAlignment), slot, kAlignment);
    builder.CreateMemSet(fields, builder.getInt8(0), size - kNext, kAlignment);
    auto* header = builder.CreateOr(typeWord(builder, call.getArgOperand(0)), uint64_t{kOwnedState} << 32);
    builder.CreateAlignedStore(header, object, kAlignment);
    return object;
}

void OwnedAllocations::reclaim(llvm::CallInst& call) {
    auto* known = llvm::dyn_cast<llvm::ConstantInt>(call.getArgOperand(1));
    auto size = known ? known->getZExtValue() : 0;
    if (size == 0 || size > kLargestInline) return;
    llvm::IRBuilder<> builder(&call);
    auto* object = call.getArgOperand(0);
    auto* target = slot(builder, size);
    auto* state = part(builder, object, kState);
    auto* isOwned = builder.CreateICmpEQ(builder.CreateAlignedLoad(builder.getInt32Ty(), state, llvm::Align(4)), builder.getInt32(kOwnedState));
    auto* cells = builder.CreateAlignedLoad(builder.getInt64Ty(), target, kAlignment);
    auto* isSimple = builder.CreateAnd(isOwned, builder.CreateICmpULT(cells, builder.getInt64(kFullCount)));
    llvm::Instruction* fast = nullptr;
    llvm::Instruction* slow = nullptr;
    llvm::SplitBlockAndInsertIfThenElse(isSimple, &call, &fast, &slow, llvm::MDBuilder(call.getContext()).createLikelyBranchWeights());
    builder.SetInsertPoint(fast);
    builder.CreateAlignedStore(builder.getInt32(0), state, llvm::Align(4));
    builder.CreateAlignedStore(cells, part(builder, object, kNext), kAlignment);
    auto* reference = builder.CreateAnd(builder.CreateLShr(builder.CreatePtrToInt(object, builder.getInt64Ty()), kReferenceShift), UINT32_MAX);
    auto* count = builder.CreateAnd(builder.CreateAdd(cells, builder.getInt64(kCount)), ~uint64_t{UINT32_MAX});
    builder.CreateAlignedStore(builder.CreateOr(count, reference), target, kAlignment);
    call.moveBefore(slow->getIterator());
}

}
