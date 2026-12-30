#include "FunctionBuilder.h"

#include "ImageAddresses.h"
#include "llvm/IR/Intrinsics.h"
#include "llvm/IR/MDBuilder.h"

namespace sora {

namespace {

constexpr llvm::CmpInst::Predicate kIntPredicates[] = {
    llvm::CmpInst::ICMP_EQ,  llvm::CmpInst::ICMP_NE,  llvm::CmpInst::ICMP_SLT, llvm::CmpInst::ICMP_SLE, llvm::CmpInst::ICMP_SGT,
    llvm::CmpInst::ICMP_SGE, llvm::CmpInst::ICMP_ULT, llvm::CmpInst::ICMP_ULE, llvm::CmpInst::ICMP_UGT, llvm::CmpInst::ICMP_UGE,
};

constexpr llvm::CmpInst::Predicate kFloatPredicates[] = {
    llvm::CmpInst::FCMP_OEQ, llvm::CmpInst::FCMP_UNE, llvm::CmpInst::FCMP_OLT,
    llvm::CmpInst::FCMP_OLE, llvm::CmpInst::FCMP_OGT, llvm::CmpInst::FCMP_OGE,
};

void copyParameterAttributes(const llvm::Function& function, llvm::CallBase& call) {
    auto& context = function.getContext();
    for (unsigned index = 0; index < call.arg_size(); ++index) {
        call.addParamAttrs(index, llvm::AttrBuilder(context, function.getAttributes().getParamAttrs(index)));
    }
}

}

FunctionBuilder::FunctionBuilder(ModuleBuilder& module, const FunctionRecord& record, llvm::Function& function)
    : module_(module), record_(record), function_(function), builder_(function.getContext()), values_(record.heads.size()) {}

void FunctionBuilder::build() {
    for (size_t block = 0; block < record_.blockStarts.size(); ++block) {
        blocks_.push_back(llvm::BasicBlock::Create(function_.getContext(), "", &function_));
    }
    landings_.resize(blocks_.size());
    std::vector<llvm::DILocation*> locations;
    if (auto* debug = module_.debug()) locations = debug->locate(record_, function_);
    for (uint32_t index = 0; index < record_.parameterTypes.size(); ++index) values_[index] = function_.getArg(index);
    for (uint32_t block = 0; block < blocks_.size(); ++block) {
        current_ = block;
        builder_.SetInsertPoint(blocks_[block]);
        for (uint32_t index = record_.blockStarts[block]; index < record_.blockEnd(block); ++index) {
            if (!locations.empty()) builder_.SetCurrentDebugLocation(locations[index]);
            values_[index] = emit(index);
        }
    }
    connectPhis();
}

llvm::Value* FunctionBuilder::emit(uint32_t index) {
    switch (record_.op(index)) {
        case Op::Param: return function_.getArg(record_.first[index]);
        case Op::Const: return emitConstant(index);
        case Op::Null: return llvm::Constant::getNullValue(typeOf(index));
        case Op::GlobalAddress: return module_.global(record_.first[index]);
        case Op::FunctionAddress: return module_.function(record_.first[index]);
        case Op::FNeg: return builder_.CreateFNeg(first(index));
        case Op::ICmp: return builder_.CreateICmp(kIntPredicates[record_.detail(index)], first(index), second(index));
        case Op::FCmp: return builder_.CreateFCmp(kFloatPredicates[record_.detail(index)], first(index), second(index));
        case Op::Offset:
            return builder_.CreateInBoundsPtrAdd(first(index), builder_.getInt64(static_cast<int32_t>(record_.second[index])));
        case Op::Index: {
            auto* element = llvm::ArrayType::get(builder_.getInt8Ty(), record_.third[index]);
            auto* base = first(index);
            bool isManaged = base->getType()->getPointerAddressSpace() == kManagedAddressSpace;
            auto flags = isManaged ? llvm::GEPNoWrapFlags::inBounds() : llvm::GEPNoWrapFlags::none();
            return builder_.CreateGEP(element, base, extendIndex(second(index)), "", flags);
        }
        case Op::Load: return emitLoad(index);
        case Op::Store: return emitStore(index);
        case Op::AtomicExchange:
        case Op::AtomicAdd:
        case Op::CompareExchange: return emitAtomic(index);
        case Op::Decode: return builder_.CreateCall(module_.decode(), first(index));
        case Op::Encode: return builder_.CreateCall(module_.encode(), first(index));
        case Op::Select: return builder_.CreateSelect(first(index), second(index), third(index));
        case Op::Phi: phis_.push_back(index); return builder_.CreatePHI(typeOf(index), record_.second[index]);
        case Op::Call:
        case Op::CallIndirect:
        case Op::Invoke:
        case Op::InvokeIndirect: return emitCall(index);
        case Op::Br: return builder_.CreateBr(blocks_[record_.first[index]]);
        case Op::CondBr:
            return builder_.CreateCondBr(first(index), blocks_[record_.second[index]], blocks_[record_.third[index]]);
        case Op::Switch: return emitSwitch(index);
        case Op::Ret: return record_.first[index] == UINT32_MAX ? builder_.CreateRetVoid() : builder_.CreateRet(first(index));
        case Op::Unreachable: return builder_.CreateUnreachable();
        case Op::ByValue:
        case Op::Known: return first(index);
        case Op::Pack: return emitPack(index);
        case Op::Extract: return emitExtract(index);
        case Op::Thread: return builder_.CreateThreadLocalAddress(module_.thread());
        case Op::AddressBits: return builder_.CreatePtrToInt(first(index), typeOf(index));
        case Op::TypeWord: return typeWord(builder_, first(index));
        case Op::ToPointer: return pointerInImage(builder_, first(index), typeOf(index));
        default: return record_.op(index) < Op::FNeg ? emitBinary(index) : emitConversion(index);
    }
}

llvm::Value* FunctionBuilder::emitBinary(uint32_t index) {
    auto* left = first(index);
    auto* right = second(index);
    switch (record_.op(index)) {
        case Op::Add: return builder_.CreateAdd(left, right);
        case Op::Sub: return builder_.CreateSub(left, right);
        case Op::Mul: return builder_.CreateMul(left, right);
        case Op::SDiv: return builder_.CreateSDiv(left, right);
        case Op::UDiv: return builder_.CreateUDiv(left, right);
        case Op::SRem: return builder_.CreateSRem(left, right);
        case Op::URem: return builder_.CreateURem(left, right);
        case Op::And: return builder_.CreateAnd(left, right);
        case Op::Or: return builder_.CreateOr(left, right);
        case Op::Xor: return builder_.CreateXor(left, right);
        case Op::Shl: return builder_.CreateShl(left, right);
        case Op::AShr: return builder_.CreateAShr(left, right);
        case Op::LShr: return builder_.CreateLShr(left, right);
        case Op::FAdd: return builder_.CreateFAdd(left, right);
        case Op::FSub: return builder_.CreateFSub(left, right);
        case Op::FMul: return builder_.CreateFMul(left, right);
        case Op::FDiv: return builder_.CreateFDiv(left, right);
        default: return builder_.CreateFRem(left, right);
    }
}

llvm::Value* FunctionBuilder::emitConversion(uint32_t index) {
    auto* value = first(index);
    auto* target = typeOf(index);
    switch (record_.op(index)) {
        case Op::Trunc: return builder_.CreateTrunc(value, target);
        case Op::ZExt: return builder_.CreateZExt(value, target);
        case Op::SExt: return builder_.CreateSExt(value, target);
        case Op::SIToFP: return builder_.CreateSIToFP(value, target);
        case Op::UIToFP: return builder_.CreateUIToFP(value, target);
        case Op::FPToSI: return builder_.CreateIntrinsic(llvm::Intrinsic::fptosi_sat, {target, value->getType()}, {value});
        case Op::FPExt: return builder_.CreateFPExt(value, target);
        case Op::FPTrunc: return builder_.CreateFPTrunc(value, target);
        default: return builder_.CreateBitCast(value, target);
    }
}

llvm::Value* FunctionBuilder::emitConstant(uint32_t index) {
    uint64_t bits = record_.first[index] | static_cast<uint64_t>(record_.second[index]) << 32;
    auto* type = typeOf(index);
    if (type->isDoubleTy()) return llvm::ConstantFP::get(type, llvm::APFloat(llvm::APFloat::IEEEdouble(), llvm::APInt(64, bits)));
    if (type->isFloatTy()) {
        return llvm::ConstantFP::get(type, llvm::APFloat(llvm::APFloat::IEEEsingle(), llvm::APInt(32, bits & UINT32_MAX)));
    }
    return llvm::ConstantInt::get(type, llvm::APInt(64, bits).trunc(type->getIntegerBitWidth()));
}

llvm::Value* FunctionBuilder::emitLoad(uint32_t index) {
    uint32_t flags = record_.detail(index);
    auto* load = builder_.CreateAlignedLoad(typeOf(index), first(index), llvm::Align(record_.second[index]), flags & kVolatile);
    auto* empty = llvm::MDNode::get(function_.getContext(), {});
    if (flags & kVolatile) load->setAtomic(llvm::AtomicOrdering::SequentiallyConsistent);
    if (flags & kAcquire && !function_.getParent()->getTargetTriple().isX86()) load->setAtomic(llvm::AtomicOrdering::Acquire);
    if (flags & kRelaxed) load->setAtomic(llvm::AtomicOrdering::Monotonic);
    if ((flags & kUndivided) == kUndivided) load->setAtomic(llvm::AtomicOrdering::Unordered);
    if (flags & kInvariant) load->setMetadata(llvm::LLVMContext::MD_invariant_load, empty);
    if (flags >> kAliasShift) load->setMetadata(llvm::LLVMContext::MD_tbaa, module_.aliasTag(flags >> kAliasShift));
    if (auto stability = record_.third[index]) {
        load->setMetadata(kStableName, llvm::MDNode::get(function_.getContext(), llvm::ConstantAsMetadata::get(builder_.getInt32(stability))));
    }
    if (flags & kNonNull && load->getType()->isPointerTy()) load->setMetadata(llvm::LLVMContext::MD_nonnull, empty);
    if (flags >> kAliasShift == kLengthGroup) {
        llvm::MDBuilder metadata(function_.getContext());
        load->setMetadata(llvm::LLVMContext::MD_range, metadata.createRange(llvm::APInt(32, 0), llvm::APInt::getSignedMinValue(32)));
    }
    return load;
}

llvm::Value* FunctionBuilder::emitStore(uint32_t index) {
    bool isVolatile = record_.detail(index) & kVolatile;
    auto* store = builder_.CreateAlignedStore(second(index), first(index), llvm::Align(record_.third[index]), isVolatile);
    if (auto group = record_.detail(index) >> kAliasShift) store->setMetadata(llvm::LLVMContext::MD_tbaa, module_.aliasTag(group));
    if (isVolatile) store->setAtomic(llvm::AtomicOrdering::SequentiallyConsistent);
    if ((record_.detail(index) & kUndivided) == kUndivided) store->setAtomic(llvm::AtomicOrdering::Unordered);
    return store;
}

llvm::Value* FunctionBuilder::emitCall(uint32_t index) {
    auto operands = record_.extra.slice(record_.second[index], record_.third[index]);
    llvm::SmallVector<llvm::Value*, 8> arguments;
    for (uint32_t operand : operands) arguments.push_back(values_[operand]);
    auto op = record_.op(index);
    llvm::FunctionCallee callee;
    if (op == Op::Call || op == Op::Invoke) {
        callee = module_.function(record_.first[index]);
    } else {
        llvm::SmallVector<llvm::Type*, 8> types;
        for (auto* argument : arguments) types.push_back(argument->getType());
        uint32_t fixed = record_.detail(index) >> kFixedCountShift;
        if (fixed) types.truncate(fixed - 1);
        callee = {llvm::FunctionType::get(typeOf(index), types, fixed != 0), first(index)};
    }
    bool returns = op == Op::Call || op == Op::CallIndirect;
    auto* call = returns ? builder_.CreateCall(callee, arguments) : emitInvoke(index, callee, arguments);
    if (auto* function = llvm::dyn_cast<llvm::Function>(callee.getCallee())) copyParameterAttributes(*function, *call);
    if (record_.detail(index)) call->addFnAttr(llvm::Attribute::get(function_.getContext(), kForeignName));
    for (auto [position, operand] : llvm::enumerate(operands)) {
        if (record_.op(operand) != Op::ByValue) continue;
        call->addParamAttrs(position, passedByValue(function_.getContext(), record_.second[operand], record_.third[operand]));
    }
    return call;
}

llvm::Value* FunctionBuilder::emitAtomic(uint32_t index) {
    constexpr auto kOrder = llvm::AtomicOrdering::SequentiallyConsistent;
    auto* address = first(index);
    auto op = record_.op(index);
    auto* value = second(index);
    llvm::Align alignment(function_.getDataLayout().getTypeStoreSize(value->getType()));
    if (op == Op::CompareExchange) {
        auto* result = builder_.CreateAtomicCmpXchg(address, value, third(index), alignment, kOrder, kOrder);
        return builder_.CreateExtractValue(result, 0);
    }
    auto operation = op == Op::AtomicAdd ? llvm::AtomicRMWInst::Add : llvm::AtomicRMWInst::Xchg;
    bool isRelaxed = op == Op::AtomicAdd && record_.detail(index) & kRelaxed;
    return builder_.CreateAtomicRMW(operation, address, value, alignment, isRelaxed ? llvm::AtomicOrdering::Monotonic : kOrder);
}

llvm::CallBase* FunctionBuilder::emitInvoke(uint32_t index, llvm::FunctionCallee callee, llvm::ArrayRef<llvm::Value*> arguments) {
    uint32_t targets = record_.second[index] + record_.third[index];
    auto* origin = builder_.GetInsertBlock();
    auto* landing = llvm::BasicBlock::Create(function_.getContext(), "", &function_);
    auto* result = builder_.CreateInvoke(callee, blocks_[record_.extra[targets]], landing, arguments);
    builder_.SetInsertPoint(landing);
    builder_.CreateLandingPad(llvm::Type::getTokenTy(function_.getContext()), 0)->setCleanup(true);
    builder_.CreateBr(blocks_[record_.extra[targets + 1]]);
    builder_.SetInsertPoint(origin);
    if (!function_.hasPersonalityFn()) function_.setPersonalityFn(module_.personality());
    landings_[current_] = landing;
    return result;
}

llvm::Value* FunctionBuilder::emitSwitch(uint32_t index) {
    uint32_t start = record_.second[index];
    uint32_t count = record_.third[index];
    auto* value = first(index);
    auto* type = llvm::cast<llvm::IntegerType>(value->getType());
    auto* result = builder_.CreateSwitch(value, blocks_[record_.extra[start]], count);
    for (uint32_t item = 0; item < count; ++item) {
        auto* key = llvm::ConstantInt::getSigned(type, static_cast<int32_t>(record_.extra[start + 1 + item * 2]));
        result->addCase(key, blocks_[record_.extra[start + 2 + item * 2]]);
    }
    return result;
}

llvm::Value* FunctionBuilder::emitPack(uint32_t index) {
    llvm::SmallVector<llvm::Value*, 8> parts;
    for (uint32_t part : record_.extra.slice(record_.second[index], record_.third[index])) parts.push_back(values_[part]);
    return module_.returnLayout(function_).pack(builder_, parts);
}

llvm::Value* FunctionBuilder::emitExtract(uint32_t index) {
    uint32_t call = record_.first[index];
    bool isDirect = record_.op(call) == Op::Call || record_.op(call) == Op::Invoke;
    const auto& layout = module_.returnLayout(isDirect ? *module_.function(record_.first[call]) : function_);
    return layout.extract(builder_, first(index), record_.second[index]);
}

llvm::Type* FunctionBuilder::typeOf(uint32_t index) const {
    return record_.type(index) == Type::Tuple ? function_.getReturnType() : module_.type(record_.type(index));
}

llvm::Value* FunctionBuilder::extendIndex(llvm::Value* index) {
    return index->getType()->isIntegerTy(64) ? index : builder_.CreateSExt(index, builder_.getInt64Ty());
}

llvm::BasicBlock* FunctionBuilder::predecessor(uint32_t block, llvm::BasicBlock* target) const {
    auto* landing = landings_[block];
    return landing && landing->getSingleSuccessor() == target ? landing : blocks_[block];
}

void FunctionBuilder::connectPhis() {
    for (uint32_t index : phis_) {
        auto* phi = llvm::cast<llvm::PHINode>(values_[index]);
        uint32_t start = record_.first[index];
        for (uint32_t item = 0; item < record_.second[index]; ++item) {
            phi->addIncoming(values_[record_.extra[start + item * 2 + 1]], predecessor(record_.extra[start + item * 2], phi->getParent()));
        }
    }
}

}
