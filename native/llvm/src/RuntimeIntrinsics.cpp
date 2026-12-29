#include "RuntimeIntrinsics.h"

#include "Format.h"
#include "llvm/IR/IRBuilder.h"
#include "llvm/IR/InlineAsm.h"
#include "llvm/IR/InstrTypes.h"
#include "llvm/Transforms/Utils/Local.h"

namespace sora {

namespace {

using Expansion = llvm::Value* (*)(llvm::IRBuilder<>& builder, llvm::CallInst& call);

template <llvm::Intrinsic::ID kIntrinsic>
llvm::Value* floating(llvm::IRBuilder<>& builder, llvm::CallInst& call) {
    return builder.CreateUnaryIntrinsic(kIntrinsic, call.getArgOperand(0));
}

template <llvm::Intrinsic::ID kIntrinsic>
llvm::Value* count(llvm::IRBuilder<>& builder, llvm::CallInst& call) {
    auto* value = call.getArgOperand(0);
    auto* result = builder.CreateBinaryIntrinsic(kIntrinsic, value, builder.getTrue());
    return builder.CreateTrunc(result, call.getType());
}

llvm::Value* population(llvm::IRBuilder<>& builder, llvm::CallInst& call) {
    return builder.CreateTrunc(builder.CreateUnaryIntrinsic(llvm::Intrinsic::ctpop, call.getArgOperand(0)), call.getType());
}

llvm::Value* absolute(llvm::IRBuilder<>& builder, llvm::CallInst& call) {
    return builder.CreateBinaryIntrinsic(llvm::Intrinsic::abs, call.getArgOperand(0), builder.getFalse());
}

llvm::Value* sign(llvm::IRBuilder<>& builder, llvm::CallInst& call) {
    auto* value = call.getArgOperand(0);
    auto* bits = builder.CreateBitCast(value, builder.getIntNTy(value->getType()->getScalarSizeInBits()));
    return builder.CreateICmpSLT(bits, llvm::Constant::getNullValue(bits->getType()));
}

template <uint16_t kFirst>
llvm::Value* isSurrogate(llvm::IRBuilder<>& builder, llvm::CallInst& call) {
    return builder.CreateICmpEQ(builder.CreateAnd(call.getArgOperand(0), 0xFC00), builder.getInt16(kFirst));
}

llvm::Value* isInfinite(llvm::IRBuilder<>& builder, llvm::CallInst& call) {
    auto* magnitude = builder.CreateUnaryIntrinsic(llvm::Intrinsic::fabs, call.getArgOperand(0));
    return builder.CreateFCmpOEQ(magnitude, llvm::ConstantFP::getInfinity(magnitude->getType()));
}

llvm::Value* vectorOf(llvm::IRBuilder<>& builder, llvm::CallInst& call) {
    auto* type = llvm::FixedVectorType::get(call.getArgOperand(0)->getType(), call.arg_size());
    llvm::Value* vector = llvm::PoisonValue::get(type);
    for (unsigned index = 0; index < call.arg_size(); ++index) vector = builder.CreateInsertElement(vector, call.getArgOperand(index), index);
    return builder.CreateBitCast(vector, call.getType());
}

llvm::Value* elementOf(llvm::IRBuilder<>& builder, llvm::CallInst& call) {
    auto* vector = call.getArgOperand(0);
    auto count = vector->getType()->getPrimitiveSizeInBits() / call.getType()->getPrimitiveSizeInBits();
    auto* elements = builder.CreateBitCast(vector, llvm::FixedVectorType::get(call.getType(), count));
    return builder.CreateExtractElement(elements, call.getArgOperand(1));
}

llvm::Value* keep(llvm::IRBuilder<>& builder, llvm::CallInst& call) {
    auto* type = llvm::FunctionType::get(builder.getVoidTy(), {call.getArgOperand(0)->getType()}, false);
    auto* result = builder.CreateCall(llvm::InlineAsm::get(type, "", "r", true), call.getArgOperand(0));
    result->addFnAttr(llvm::Attribute::get(builder.getContext(), kLeafName));
    result->setDoesNotThrow();
    return result;
}

constexpr std::pair<const char*, Expansion> kExpansions[] = {
    {"sora.keep", keep},
    {"Kotlin_Interop_Vector4f_of", vectorOf},
    {"Kotlin_Interop_Vector4i32_of", vectorOf},
    {"sora.element.I8", elementOf},
    {"sora.element.I32", elementOf},
    {"sora.element.I64", elementOf},
    {"sora.element.F32", elementOf},
    {"sora.element.F64", elementOf},
    {"Kotlin_math_sqrt", floating<llvm::Intrinsic::sqrt>},
    {"Kotlin_math_sqrtf", floating<llvm::Intrinsic::sqrt>},
    {"Kotlin_math_abs", floating<llvm::Intrinsic::fabs>},
    {"Kotlin_math_absf", floating<llvm::Intrinsic::fabs>},
    {"Kotlin_math_absi", absolute},
    {"Kotlin_math_absl", absolute},
    {"Kotlin_math_Double_signBit", sign},
    {"Kotlin_math_Float_signBit", sign},
    {"Kotlin_Double_isInfinite", isInfinite},
    {"Kotlin_Float_isInfinite", isInfinite},
    {"Kotlin_Int_countOneBits", population},
    {"Kotlin_Long_countOneBits", population},
    {"Kotlin_Int_countLeadingZeroBits", count<llvm::Intrinsic::ctlz>},
    {"Kotlin_Long_countLeadingZeroBits", count<llvm::Intrinsic::ctlz>},
    {"Kotlin_Int_countTrailingZeroBits", count<llvm::Intrinsic::cttz>},
    {"Kotlin_Long_countTrailingZeroBits", count<llvm::Intrinsic::cttz>},
    {"Kotlin_Char_isHighSurrogate", isSurrogate<0xD800>},
    {"Kotlin_Char_isLowSurrogate", isSurrogate<0xDC00>},
};

}

void expandRuntimeCalls(llvm::Module& module) {
    for (auto [name, expand] : kExpansions) {
        auto* function = module.getFunction(name);
        if (!function || !function->isDeclaration()) continue;
        for (auto* user : llvm::make_early_inc_range(function->users())) {
            auto* site = llvm::dyn_cast<llvm::CallBase>(user);
            if (!site || site->getCalledOperand() != function) continue;
            auto* invoke = llvm::dyn_cast<llvm::InvokeInst>(site);
            auto* call = invoke ? llvm::changeToCall(invoke) : llvm::cast<llvm::CallInst>(site);
            llvm::IRBuilder<> builder(call);
            call->replaceAllUsesWith(expand(builder, *call));
            call->eraseFromParent();
        }
        if (function->use_empty()) function->eraseFromParent();
    }
}

}
