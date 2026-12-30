#include "Allocations.h"

#include "EscapeQueries.h"
#include "Format.h"
#include "ImageAddresses.h"
#include "ThreadState.h"
#include "llvm/IR/MDBuilder.h"
#include "llvm/Transforms/Utils/BasicBlockUtils.h"

namespace sora {

namespace {

constexpr char kFamily[] = "sora";
constexpr char kAllocate[] = "sora_allocate";
constexpr char kOwn[] = "sora_own";
constexpr char kSiteCounts[] = "sora_site_counts";
constexpr unsigned kTop = 0;
constexpr unsigned kLimit = 8;
constexpr unsigned kTypeGroup = 1;
constexpr unsigned kThreadGroup = 3;
const llvm::Align kAlignment(8);

llvm::MDNode* tagOf(llvm::LLVMContext& context, unsigned group) {
    llvm::MDBuilder builder(context);
    auto* type = builder.createTBAAScalarTypeNode(std::to_string(group), builder.createTBAARoot("sora"));
    return builder.createTBAAStructTagNode(type, type, 0);
}

llvm::LoadInst* loadChanging(llvm::IRBuilder<>& builder, llvm::Value* address, llvm::MDNode* tag) {
    auto* load = builder.CreateAlignedLoad(builder.getInt64Ty(), address, kAlignment);
    load->setAtomic(llvm::AtomicOrdering::Monotonic);
    load->setMetadata(llvm::LLVMContext::MD_tbaa, tag);
    return load;
}

llvm::Value* countSite(llvm::CallInst& call) {
    auto word = llvm::cast<llvm::ConstantInt>(call.getArgOperand(1))->getZExtValue();
    auto size = word & UINT32_MAX;
    auto site = word >> 32;
    llvm::IRBuilder<> builder(&call);
    if (site) {
        auto* counts = call.getModule()->getOrInsertGlobal(kSiteCounts, builder.getInt64Ty());
        auto* place = builder.CreateConstInBoundsGEP1_64(builder.getInt64Ty(), counts, (site - 1) * 2);
        auto add = [&](llvm::Value* address, uint64_t value) {
            builder.CreateAtomicRMW(llvm::AtomicRMWInst::Add, address, builder.getInt64(value), kAlignment, llvm::AtomicOrdering::Monotonic);
        };
        add(place, 1);
        add(builder.CreateConstInBoundsGEP1_64(builder.getInt64Ty(), place, 1), size);
    }
    return builder.getInt64(size);
}

void expand(llvm::CallInst& call, ThreadState& state, llvm::FunctionCallee allocate) {
    auto& context = call.getContext();
    auto* threadTag = tagOf(context, kThreadGroup);
    auto* type = call.getArgOperand(0);
    llvm::IRBuilder<> builder(&call);
    auto* topAddress = state.field(builder, kTop);
    auto* top = loadChanging(builder, topAddress, threadTag);
    auto* limit = loadChanging(builder, state.field(builder, kLimit), threadTag);
    auto* next = builder.CreateAdd(top, countSite(call));
    llvm::Instruction* fast = nullptr;
    llvm::Instruction* slow = nullptr;
    llvm::SplitBlockAndInsertIfThenElse(builder.CreateICmpULE(next, limit), &call, &fast, &slow);
    builder.SetInsertPoint(fast);
    builder.CreateAlignedStore(next, topAddress, kAlignment)->setMetadata(llvm::LLVMContext::MD_tbaa, threadTag);
    auto* reserved = builder.CreateIntToPtr(top, call.getType());
    auto* header = typeWord(builder, type);
    builder.CreateAlignedStore(header, reserved, kAlignment)->setMetadata(llvm::LLVMContext::MD_tbaa, tagOf(context, kTypeGroup));
    builder.SetInsertPoint(slow);
    auto* created = builder.CreateCall(allocate, {type, builder.getInt32(0)});
    builder.SetInsertPoint(&call);
    auto* result = builder.CreatePHI(call.getType(), 2);
    result->addIncoming(reserved, fast->getParent());
    result->addIncoming(created, slow->getParent());
    call.replaceAllUsesWith(result);
    call.eraseFromParent();
}

void expandOwned(llvm::CallInst& call) {
    auto& context = call.getContext();
    auto* type = llvm::FunctionType::get(call.getType(), {llvm::PointerType::get(context, 0)}, false);
    auto own = call.getModule()->getOrInsertFunction(kOwn, type);
    auto* created = llvm::CallInst::Create(own, {call.getArgOperand(0)}, "", call.getIterator());
    created->setDebugLoc(call.getDebugLoc());
    created->setDoesNotThrow();
    created->setMemoryEffects(llvm::MemoryEffects::inaccessibleMemOnly());
    for (auto attribute : {llvm::Attribute::NoAlias, llvm::Attribute::NonNull}) created->addRetAttr(attribute);
    created->addRetAttr(llvm::Attribute::getWithAlignment(context, kAlignment));
    call.replaceAllUsesWith(created);
    call.eraseFromParent();
}

void markOwned(llvm::Function& allocator) {
    for (auto* user : allocator.users()) {
        auto* call = llvm::dyn_cast<llvm::CallInst>(user);
        auto* size = call ? llvm::dyn_cast<llvm::ConstantInt>(call->getArgOperand(1)) : nullptr;
        if (!size || !(size->getZExtValue() & kOwnedAllocation)) continue;
        call->setArgOperand(1, llvm::ConstantInt::get(size->getType(), size->getZExtValue() & UINT32_MAX));
        call->addFnAttr(llvm::Attribute::get(call->getContext(), kOwnedName));
    }
}

void describeReclaim(llvm::Module& module) {
    auto* function = module.getFunction(kReclaimName);
    if (!function) return;
    function->setDoesNotThrow();
    function->setWillReturn();
    function->setMemoryEffects(llvm::MemoryEffects::inaccessibleOrArgMemOnly());
    function->addParamAttr(0, llvm::Attribute::getWithCaptureInfo(module.getContext(), llvm::CaptureInfo::none()));
}

}

bool isCallTo(const llvm::Value& value, llvm::StringRef name) {
    auto* call = llvm::dyn_cast<llvm::CallInst>(&value);
    return call && call->getCalledFunction() && call->getCalledFunction()->getName() == name;
}

void describeQuery(llvm::Module& module) {
    auto* query = module.getFunction(kEscapedName);
    if (!query) return;
    query->setDoesNotThrow();
    query->setWillReturn();
    query->setMemoryEffects(llvm::MemoryEffects::inaccessibleMemOnly());
    query->addParamAttr(0, llvm::Attribute::getWithCaptureInfo(module.getContext(), llvm::CaptureInfo::none()));
}

void describeAllocations(llvm::Module& module) {
    describeReclaim(module);
    auto* function = module.getFunction(kNewName);
    if (!function) return;
    markOwned(*function);
    auto& context = module.getContext();
    function->setDoesNotThrow();
    function->setWillReturn();
    function->setMemoryEffects(llvm::MemoryEffects::inaccessibleMemOnly());
    function->addRetAttr(llvm::Attribute::NoAlias);
    function->addRetAttr(llvm::Attribute::NonNull);
    function->addRetAttr(llvm::Attribute::getWithAlignment(context, kAlignment));
    function->addFnAttr(llvm::Attribute::getWithAllocSizeArgs(context, 1, std::nullopt));
    function->addFnAttr(llvm::Attribute::get(context, llvm::Attribute::AllocKind, static_cast<uint64_t>(llvm::AllocFnKind::Alloc)));
    function->addFnAttr("alloc-family", kFamily);
    describeQuery(module);
}

void expandAllocations(llvm::Module& module) {
    confirmEscapes(module);
    auto* function = module.getFunction(kNewName);
    if (!function) return;
    if (!function->use_empty()) {
        ThreadState state(module);
        auto* type = llvm::FunctionType::get(function->getReturnType(), {llvm::PointerType::get(module.getContext(), 0), llvm::Type::getInt32Ty(module.getContext())}, false);
        auto allocate = module.getOrInsertFunction(kAllocate, type);
        for (auto* user : llvm::make_early_inc_range(function->users())) {
            auto& call = *llvm::cast<llvm::CallInst>(user);
            if (call.hasFnAttr(kOwnedName)) expandOwned(call);
            else expand(call, state, allocate);
        }
    }
    function->eraseFromParent();
}

}
