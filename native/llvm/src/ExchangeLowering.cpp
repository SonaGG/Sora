#include "ExchangeLowering.h"

#include "llvm/ADT/STLExtras.h"
#include "llvm/CodeGen/TargetSubtargetInfo.h"
#include "llvm/IR/IRBuilder.h"
#include "llvm/IR/InlineAsm.h"
#include "llvm/IR/InstIterator.h"

namespace sora {

namespace {

constexpr char kNarrow[] = "casal ${0:w}, ${3:w}, [$1]";
constexpr char kWide[] = "casal ${0:x}, ${3:x}, [$1]";
constexpr char kConstraints[] = "=r,r,0,r,~{memory}";

unsigned widthOf(const llvm::AtomicCmpXchgInst& exchange) {
    return exchange.getModule()->getDataLayout().getTypeSizeInBits(exchange.getNewValOperand()->getType());
}

void lower(llvm::AtomicCmpXchgInst& exchange) {
    llvm::IRBuilder<> builder(&exchange);
    auto* expected = exchange.getCompareOperand();
    auto* type = expected->getType();
    auto* signature = llvm::FunctionType::get(type, {exchange.getPointerOperand()->getType(), type, type}, false);
    auto* instruction = llvm::InlineAsm::get(signature, widthOf(exchange) == 32 ? kNarrow : kWide, kConstraints, true);
    auto* previous = builder.CreateCall(instruction, {exchange.getPointerOperand(), expected, exchange.getNewValOperand()});
    previous->setDoesNotThrow();
    auto* result = builder.CreateInsertValue(llvm::PoisonValue::get(exchange.getType()), previous, 0);
    exchange.replaceAllUsesWith(builder.CreateInsertValue(result, builder.CreateICmpEQ(previous, expected), 1));
    exchange.eraseFromParent();
}

}

void lowerExchanges(llvm::Module& module, const llvm::TargetMachine& machine) {
    if (!machine.getTargetTriple().isAArch64()) return;
    for (auto& function : module) {
        if (function.isDeclaration() || !machine.getSubtargetImpl(function)->checkFeatures("+lse")) continue;
        for (auto& instruction : llvm::make_early_inc_range(llvm::instructions(function))) {
            auto* exchange = llvm::dyn_cast<llvm::AtomicCmpXchgInst>(&instruction);
            if (exchange && (widthOf(*exchange) == 32 || widthOf(*exchange) == 64)) lower(*exchange);
        }
    }
}

}
