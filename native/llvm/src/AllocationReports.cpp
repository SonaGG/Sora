#include "Allocations.h"
#include "CodeRegions.h"
#include "Format.h"
#include "llvm/IR/DebugInfoMetadata.h"
#include "llvm/IR/DiagnosticInfo.h"
#include "llvm/IR/InstIterator.h"

namespace sora {

namespace {

constexpr char kReport[] = "sora-allocation";
constexpr char kSeparator = '\t';

bool isChecked(const llvm::Function& function, bool collects) {
    if (function.hasFnAttribute(llvm::Attribute::AlwaysInline) && (collects || function.use_empty())) return false;
    return function.hasFnAttribute(kAllocationFreeName) && !function.isDeclaration() && !function.hasAvailableExternallyLinkage();
}

std::string describe(const llvm::Instruction& allocation, const llvm::Function& function) {
    std::string text;
    llvm::raw_string_ostream stream(text);
    stream << kReport << kSeparator << function.getName() << kSeparator << llvm::cast<llvm::CallInst>(allocation).getArgOperand(0)->getName();
    for (const llvm::DILocation* location = allocation.getDebugLoc(); location; location = location->getInlinedAt()) {
        if (!location->getLine()) continue;
        auto directory = location->getDirectory();
        stream << kSeparator << location->getScope()->getSubprogram()->getName() << kSeparator << directory << (directory.empty() ? "" : "/") << location->getFilename();
        stream << kSeparator << location->getLine() << kSeparator << location->getColumn();
    }
    return text;
}

}

void reportAllocations(llvm::Module& module, bool collects) {
    if (!module.getFunction(kNewName)) return;
    for (auto& function : module) {
        if (!isChecked(function, collects)) continue;
        auto failing = failingBlocks(function, !collects);
        for (auto& instruction : llvm::instructions(function)) {
            if (!isCallTo(instruction, kNewName) || failing.contains(instruction.getParent())) continue;
            if (llvm::cast<llvm::CallInst>(instruction).hasFnAttr(kOwnedName)) continue;
            module.getContext().diagnose(llvm::DiagnosticInfoGeneric(describe(instruction, function)));
        }
    }
}

}
