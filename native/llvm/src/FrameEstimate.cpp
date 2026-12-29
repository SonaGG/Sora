#include "FrameEstimate.h"

#include "llvm/IR/InstIterator.h"
#include "llvm/IR/IntrinsicInst.h"

namespace sora {

namespace {

constexpr unsigned kMaximumSeparateSlots = 2048;

bool keepsSlot(const llvm::Instruction& instruction) {
    if (llvm::isa<llvm::PHINode>(instruction)) return true;
    return llvm::isa<llvm::GCRelocateInst>(instruction) && instruction.isUsedOutsideOfBlock(instruction.getParent());
}

}

bool needsSharedSlots(const llvm::Module& module) {
    return llvm::any_of(module, [](const llvm::Function& function) {
        return llvm::count_if(llvm::instructions(function), keepsSlot) > kMaximumSeparateSlots;
    });
}

}
