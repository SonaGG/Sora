#include "FrameTables.h"

#include "llvm/IR/InstIterator.h"
#include "llvm/IR/IntrinsicInst.h"
#include "llvm/IR/Statepoint.h"

namespace sora {

namespace {

bool isCall(const llvm::Instruction& instruction) {
    auto* call = llvm::dyn_cast<llvm::CallBase>(&instruction);
    return call && (!llvm::isa<llvm::IntrinsicInst>(call) || llvm::isa<llvm::GCStatepointInst>(call));
}

}

void requireFrameTables(llvm::Module& module) {
    for (auto& function : module) {
        if (function.isDeclaration()) continue;
        if (llvm::any_of(llvm::instructions(function), isCall)) function.setUWTableKind(llvm::UWTableKind::Sync);
        else if (module.getTargetTriple().isOSBinFormatELF()) function.removeFnAttr(llvm::Attribute::UWTable);
    }
}

}
