#include "InlineCredits.h"

#include "Allocations.h"
#include "Format.h"
#include "llvm/IR/InstrTypes.h"
#include "llvm/IR/Instructions.h"

namespace sora {

namespace {

constexpr unsigned kCallCost = 25;
constexpr unsigned kArgumentCost = 5;
constexpr unsigned kLargestFailureCredit = 100;
constexpr unsigned kFrameCredit = 250;

bool isConversion(const llvm::CallBase& call) {
    auto* callee = call.getCalledFunction();
    return callee && (callee->getName() == kDecodeName || callee->getName() == kEncodeName);
}

unsigned costOf(const llvm::CallBase& call) { return kCallCost + kArgumentCost * call.arg_size(); }

unsigned creditOf(const llvm::Function& function) {
    unsigned conversions = 0;
    unsigned failures = 0;
    bool delaysFrames = false;
    for (auto& block : function) {
        bool isFailure = llvm::isa<llvm::UnreachableInst>(block.getTerminator());
        for (auto& instruction : block) {
            auto* call = llvm::dyn_cast<llvm::CallBase>(&instruction);
            delaysFrames |= isCallTo(instruction, kEscapedName);
            if (call && isConversion(*call)) conversions += costOf(*call);
            else if (call && (isFailure || call->hasFnAttr(llvm::Attribute::Cold))) failures += costOf(*call);
        }
    }
    return conversions + std::min(failures, kLargestFailureCredit) + (delaysFrames ? kFrameCredit : 0);
}

}

void creditCheapCalls(llvm::Module& module) {
    for (auto& function : module) {
        if (auto credit = creditOf(function)) function.addFnAttr("call-threshold-bonus", std::to_string(credit));
    }
}

}
