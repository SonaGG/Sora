#include "ThreadState.h"

#include "Format.h"
#include "llvm/IR/InlineAsm.h"
#include "llvm/Transforms/Utils/BasicBlockUtils.h"
#include "llvm/IR/MDBuilder.h"

namespace sora {

namespace {

constexpr unsigned kThreadWords = 8;
constexpr unsigned kCellClasses = 96;
constexpr unsigned kAnchorStack = 32;
constexpr unsigned kAnchorAddress = 40;
constexpr unsigned kState = 48;
constexpr uint32_t kRunning = 1;
constexpr uint32_t kOutside = 2;
constexpr char kStopFlag[] = "sora_stop_requested";

constexpr char kCaptureX64[] = "leaq (%rip), $0\n\tmovq %rsp, $1";
constexpr char kSavedWindowsX64[] = "=r,=r,~{rbx},~{rbp},~{rsi},~{rdi},~{r12},~{r13},~{r14},~{r15},~{memory}";
constexpr char kSavedSystemVX64[] = "=r,=r,~{rbx},~{rbp},~{r12},~{r13},~{r14},~{r15},~{memory}";
constexpr char kCaptureArm64[] = "adr $0, . + 4\n\tmov $1, sp\n\tstp x29, $1, [$2]";
constexpr char kSavedArm64[] =
    "=&r,=&r,r,~{x19},~{x20},~{x21},~{x22},~{x23},~{x24},~{x25},~{x26},~{x27},~{x28},~{memory}";

}

llvm::GlobalVariable* ThreadState::threadLocal(const char* name, unsigned words) {
    if (auto* existing = module_.getNamedGlobal(name)) return existing;
    auto& triple = module_.getTargetTriple();
    auto* type = llvm::ArrayType::get(llvm::Type::getInt64Ty(module_.getContext()), words);
    auto* thread = new llvm::GlobalVariable(module_, type, false, llvm::GlobalValue::ExternalLinkage, nullptr, name, nullptr,
                                            llvm::GlobalValue::LocalExecTLSModel);
    thread->setAlignment(llvm::Align(triple.isOSWindows() ? 64 : 8));
    thread->setDSOLocal(triple.isOSBinFormatELF());
    return thread;
}

llvm::GlobalVariable* ThreadState::stopFlag() {
    if (auto* existing = module_.getNamedGlobal(kStopFlag)) return existing;
    auto* flag = new llvm::GlobalVariable(module_, llvm::Type::getInt32Ty(module_.getContext()), false, llvm::GlobalValue::ExternalLinkage,
                                          nullptr, kStopFlag);
    flag->setDSOLocal(true);
    return flag;
}

llvm::FunctionCallee ThreadState::runtimeFunction(const char* name, llvm::ArrayRef<llvm::Type*> parameters, bool isLeaf) {
    auto* type = llvm::FunctionType::get(llvm::Type::getVoidTy(module_.getContext()), parameters, false);
    auto callee = module_.getOrInsertFunction(name, type);
    auto* function = llvm::cast<llvm::Function>(callee.getCallee());
    function->addFnAttr(kOwnName);
    function->setDoesNotThrow();
    function->setDSOLocal(true);
    if (isLeaf) function->addFnAttr(kLeafName);
    return callee;
}

llvm::Value* ThreadState::field(llvm::IRBuilder<>& builder, unsigned offset) {
    return builder.CreateConstInBoundsGEP1_32(builder.getInt8Ty(), builder.CreateThreadLocalAddress(threadLocal(kThreadName, kThreadWords)), offset);
}

llvm::Value* ThreadState::ownedCells(llvm::IRBuilder<>& builder, unsigned index) {
    return builder.CreateConstInBoundsGEP1_32(builder.getInt64Ty(), builder.CreateThreadLocalAddress(threadLocal(kCellsName, kCellClasses)), index);
}

llvm::Value* ThreadState::captureAnchor(llvm::IRBuilder<>& builder) {
    auto& triple = module_.getTargetTriple();
    auto* type = llvm::StructType::get(builder.getInt64Ty(), builder.getInt64Ty());
    if (triple.isAArch64()) {
        auto& start = builder.GetInsertBlock()->getParent()->getEntryBlock();
        llvm::IRBuilder<> entry(&start, start.getFirstInsertionPt());
        auto* registers = entry.CreateAlloca(llvm::ArrayType::get(builder.getInt64Ty(), 2));
        auto* signature = llvm::FunctionType::get(type, builder.getPtrTy(), false);
        auto* anchor = builder.CreateCall(llvm::InlineAsm::get(signature, kCaptureArm64, kSavedArm64, true), registers);
        return builder.CreateInsertValue(anchor, builder.CreatePtrToInt(registers, builder.getInt64Ty()), 1);
    }
    auto* signature = llvm::FunctionType::get(type, false);
    const char* clobbers = triple.isOSWindows() ? kSavedWindowsX64 : kSavedSystemVX64;
    return builder.CreateCall(llvm::InlineAsm::get(signature, kCaptureX64, clobbers, true));
}

void ThreadState::leave(llvm::IRBuilder<>& builder) {
    auto* anchor = captureAnchor(builder);
    builder.CreateStore(builder.CreateExtractValue(anchor, 1), field(builder, kAnchorStack));
    builder.CreateStore(builder.CreateExtractValue(anchor, 0), field(builder, kAnchorAddress));
    builder.CreateAlignedStore(builder.getInt32(kOutside), field(builder, kState), llvm::Align(4))->setAtomic(llvm::AtomicOrdering::Release);
}

void ThreadState::enter(llvm::IRBuilder<>& builder) {
    builder.CreateAlignedStore(builder.getInt32(kRunning), field(builder, kState), llvm::Align(4))->setAtomic(llvm::AtomicOrdering::Monotonic);
    builder.CreateFence(llvm::AtomicOrdering::SequentiallyConsistent, llvm::SyncScope::SingleThread);
    auto* stopping = isStopping(builder);
    auto* rare = llvm::MDBuilder(module_.getContext()).createUnlikelyBranchWeights();
    auto* waiting = llvm::SplitBlockAndInsertIfThen(stopping, builder.GetInsertPoint(), false, rare);
    llvm::IRBuilder<>(waiting).CreateCall(runtimeFunction("sora_return"))->setTailCallKind(llvm::CallInst::TCK_NoTail);
}

llvm::Value* ThreadState::isStopping(llvm::IRBuilder<>& builder) {
    if (module_.getTargetTriple().isX86()) {
        auto* type = llvm::FunctionType::get(builder.getInt8Ty(), builder.getPtrTy(), false);
        auto* test = llvm::InlineAsm::get(type, "cmpl $$0, $1", "={@ccne},*m,~{dirflag},~{fpsr},~{flags}", true);
        auto* result = builder.CreateCall(type, test, stopFlag());
        result->addParamAttr(0, llvm::Attribute::get(module_.getContext(), llvm::Attribute::ElementType, builder.getInt32Ty()));
        result->addFnAttr(llvm::Attribute::get(module_.getContext(), kLeafName));
        return builder.CreateICmpNE(result, builder.getInt8(0));
    }
    auto* requested = builder.CreateAlignedLoad(builder.getInt32Ty(), stopFlag(), llvm::Align(4));
    requested->setAtomic(llvm::AtomicOrdering::Monotonic);
    return builder.CreateICmpNE(requested, builder.getInt32(0));
}

}
