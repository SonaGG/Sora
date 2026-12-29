#include "LoopCopy.h"

#include "Format.h"
#include "llvm/ADT/SmallBitVector.h"
#include "llvm/IR/DIBuilder.h"
#include "llvm/IR/IntrinsicInst.h"
#include "llvm/IR/Operator.h"
#include "llvm/Transforms/Utils/Cloning.h"

namespace sora {

namespace {

constexpr size_t kMostInputs = 12;
constexpr size_t kMostResults = 3;
const auto kSameModule = llvm::RF_NoModuleLevelChanges | llvm::RF_IgnoreMissingLocals;

bool isManaged(const llvm::Value* value) { return value->getType()->isPtrOrPtrVectorTy() && value->getType()->getPointerAddressSpace() == kManagedAddressSpace; }

bool isNarrow(const llvm::Value* value) { return value->getType()->isPtrOrPtrVectorTy() && value->getType()->getPointerAddressSpace() == kNarrowAddressSpace; }

bool isObject(const llvm::Value* value, llvm::SmallPtrSetImpl<const llvm::Value*>& visited) {
    if (!isManaged(value) || !visited.insert(value).second) return true;
    if (llvm::isa<llvm::GEPOperator>(value)) return false;
    if (auto* phi = llvm::dyn_cast<llvm::PHINode>(value)) {
        return llvm::all_of(phi->incoming_values(), [&](const llvm::Value* incoming) { return isObject(incoming, visited); });
    }
    if (!llvm::isa<llvm::SelectInst, llvm::FreezeInst, llvm::CastInst>(value)) return true;
    return llvm::all_of(llvm::cast<llvm::User>(value)->operands(), [&](const llvm::Value* operand) { return isObject(operand, visited); });
}

bool isPlainCall(const llvm::CallBase& call) {
    switch (call.getIntrinsicID()) {
        case llvm::Intrinsic::abs:
        case llvm::Intrinsic::smax:
        case llvm::Intrinsic::smin:
        case llvm::Intrinsic::umax:
        case llvm::Intrinsic::umin:
        case llvm::Intrinsic::ctpop:
        case llvm::Intrinsic::ctlz:
        case llvm::Intrinsic::cttz:
        case llvm::Intrinsic::bswap:
        case llvm::Intrinsic::fshl:
        case llvm::Intrinsic::fshr:
        case llvm::Intrinsic::fabs:
        case llvm::Intrinsic::sqrt:
        case llvm::Intrinsic::copysign:
        case llvm::Intrinsic::minimum:
        case llvm::Intrinsic::maximum:
        case llvm::Intrinsic::fptosi_sat: return true;
        default: return false;
    }
}

bool isPlain(const llvm::Instruction& instruction) {
    if (isNarrow(&instruction) || instruction.isAtomic() || instruction.isVolatile()) return false;
    if (isManaged(&instruction)) return llvm::isa<llvm::GetElementPtrInst>(instruction);
    if (auto* call = llvm::dyn_cast<llvm::CallBase>(&instruction)) return isPlainCall(*call);
    if (auto* store = llvm::dyn_cast<llvm::StoreInst>(&instruction)) return !store->getValueOperand()->getType()->isPointerTy();
    return !llvm::isa<llvm::AllocaInst>(instruction);
}

void moveScopes(llvm::Function& function, llvm::DISubprogram& origin) {
    auto& context = function.getContext();
    llvm::DIBuilder builder(*function.getParent(), false, origin.getUnit());
    auto* scope = builder.createFunction(origin.getFile(), origin.getName(), function.getName(), origin.getFile(), origin.getLine(), origin.getType(),
                                         origin.getScopeLine(), origin.getFlags(), origin.getSPFlags());
    builder.finalizeSubprogram(scope);
    function.setSubprogram(scope);
    llvm::DenseMap<const llvm::MDNode*, llvm::MDNode*> cache;
    for (auto& block : function) {
        for (auto& instruction : block) {
            auto location = instruction.getDebugLoc();
            if (location) instruction.setDebugLoc(llvm::DebugLoc::replaceInlinedAtSubprogram(location, *scope, context, cache));
        }
    }
}

}

std::optional<LoopCopy> LoopCopy::of(llvm::Loop& loop) {
    LoopCopy copy(loop);
    return copy.collect() ? std::optional(std::move(copy)) : std::nullopt;
}

bool LoopCopy::collect() {
    if (!loop_->isLoopSimplifyForm() || !loop_->isLoopExiting(loop_->getLoopLatch())) return false;
    bool usesMemory = false;
    for (auto* block : loop_->blocks()) {
        if (!llvm::all_of(*block, isPlain)) return false;
        for (auto& instruction : *block) {
            usesMemory |= instruction.mayReadOrWriteMemory();
            for (auto* operand : instruction.operand_values()) {
                if (!isInside(operand) && !require(operand)) return false;
            }
        }
    }
    if (!usesMemory || inputs_.size() > kMostInputs) return false;
    loop_->getUniqueExitBlocks(exits_);
    return llvm::all_of(exits_, [this](auto* exit) { return assignSlots(*exit); }) && slots_.size() + (exits_.size() > 1) <= kMostResults;
}

bool LoopCopy::isInside(const llvm::Value* value) const {
    auto* instruction = llvm::dyn_cast<llvm::Instruction>(value);
    return instruction ? loop_->contains(instruction) : !llvm::isa<llvm::Argument>(value);
}

bool LoopCopy::assignSlots(llvm::BasicBlock& exit) {
    llvm::SmallBitVector used(slots_.size() + kMostResults + 1);
    for (auto& phi : exit.phis()) {
        if (phi.getType()->isPointerTy() || used.count() > kMostResults) return false;
        for (auto& value : phi.incoming_values()) {
            if (!isInside(value) && !require(value)) return false;
        }
        unsigned slot = 0;
        while (slot < slots_.size() && (used[slot] || slots_[slot] != phi.getType())) ++slot;
        if (slot == slots_.size()) slots_.push_back(phi.getType());
        used.set(slot);
        slotOf_[&phi] = slot;
    }
    return true;
}

bool LoopCopy::require(llvm::Value* value) {
    if (llvm::isa<llvm::Constant>(value) || inputs_.contains(value)) return true;
    if (isNarrow(value)) return false;
    if (auto* address = llvm::dyn_cast<llvm::GetElementPtrInst>(value); address && isManaged(value)) {
        if (addresses_.contains(address)) return true;
        if (!llvm::all_of(address->operand_values(), [this](llvm::Value* operand) { return require(operand); })) return false;
        addresses_.insert(address);
        return true;
    }
    llvm::SmallPtrSet<const llvm::Value*, 8> visited;
    if (isManaged(value) && !isObject(value, visited)) return false;
    inputs_.insert(value);
    return true;
}

llvm::Type* LoopCopy::resultType() const {
    auto& context = loop_->getHeader()->getContext();
    auto types = slots_;
    if (exits_.size() > 1) types.push_back(llvm::Type::getInt32Ty(context));
    return types.empty() ? llvm::Type::getVoidTy(context) : llvm::StructType::get(context, types);
}

void LoopCopy::leave(llvm::BasicBlock& exit, llvm::BasicBlock& copy, unsigned index, llvm::ValueToValueMapTy& values) const {
    llvm::IRBuilder<> builder(&copy);
    llvm::SmallVector<llvm::PHINode*, 4> phis;
    for (auto& phi : exit.phis()) {
        phis.push_back(llvm::cast<llvm::PHINode>(builder.Insert(phi.clone())));
        llvm::RemapInstruction(phis.back(), values, kSameModule);
    }
    auto* type = resultType();
    if (type->isVoidTy()) {
        builder.CreateRetVoid();
        return;
    }
    llvm::Value* result = llvm::PoisonValue::get(type);
    for (auto [phi, value] : llvm::zip(exit.phis(), phis)) result = builder.CreateInsertValue(result, value, slotOf_.lookup(&phi));
    if (exits_.size() > 1) result = builder.CreateInsertValue(result, builder.getInt32(index), slots_.size());
    builder.CreateRet(result);
}

llvm::Function* LoopCopy::build(const llvm::Twine& name) const {
    auto& origin = *loop_->getHeader()->getParent();
    auto& context = origin.getContext();
    llvm::SmallVector<llvm::Type*, 8> types;
    for (auto* input : inputs_) types.push_back(input->getType());
    auto* function = llvm::Function::Create(llvm::FunctionType::get(resultType(), types, false), llvm::GlobalValue::InternalLinkage, name, origin.getParent());
    function->setGC(origin.getGC());
    function->setUnnamedAddr(llvm::GlobalValue::UnnamedAddr::Global);
    for (auto kind : {llvm::Attribute::NullPointerIsValid, llvm::Attribute::NoInline, llvm::Attribute::NoUnwind}) function->addFnAttr(kind);
    function->addFnAttr(kOwnName);

    llvm::ValueToValueMapTy values;
    for (auto [input, argument] : llvm::zip(inputs_, function->args())) values[input] = &argument;
    auto* entry = llvm::BasicBlock::Create(context, "", function);
    llvm::IRBuilder<> builder(entry);
    for (auto* address : addresses_) {
        auto* copy = builder.Insert(address->clone());
        llvm::RemapInstruction(copy, values, kSameModule);
        values[address] = copy;
    }
    values[loop_->getLoopPreheader()] = entry;
    llvm::SmallVector<llvm::BasicBlock*, 8> blocks;
    for (auto* block : loop_->blocks()) {
        blocks.push_back(llvm::CloneBasicBlock(block, values, "", function));
        values[block] = blocks.back();
    }
    for (auto* exit : exits_) values[exit] = llvm::BasicBlock::Create(context, "", function);
    llvm::remapInstructionsInBlocks(blocks, values);
    builder.CreateBr(llvm::cast<llvm::BasicBlock>(values[loop_->getHeader()]));
    for (auto [index, exit] : llvm::enumerate(exits_)) leave(*exit, *llvm::cast<llvm::BasicBlock>(values[exit]), index, values);
    if (auto* scope = origin.getSubprogram()) moveScopes(*function, *scope);
    return function;
}

llvm::BasicBlock* LoopCopy::call(llvm::Function& function) const {
    auto& origin = *loop_->getHeader()->getParent();
    auto* block = llvm::BasicBlock::Create(function.getContext(), "", &origin, loop_->getHeader());
    llvm::IRBuilder<> builder(block);
    if (auto* scope = origin.getSubprogram()) {
        auto location = loop_->getStartLoc();
        builder.SetCurrentDebugLocation(location ? location : llvm::DebugLoc(llvm::DILocation::get(function.getContext(), 0, 0, scope)));
    }
    auto* call = builder.CreateCall(&function, inputs_.getArrayRef());
    llvm::SmallVector<llvm::Value*, 4> results;
    for (unsigned index = 0; index < slots_.size(); ++index) results.push_back(builder.CreateExtractValue(call, index));
    if (exits_.size() == 1) {
        builder.CreateBr(exits_.front());
    } else {
        auto* choice = builder.CreateSwitch(builder.CreateExtractValue(call, slots_.size()), exits_.front(), exits_.size() - 1);
        for (auto [index, exit] : llvm::enumerate(exits_)) {
            if (index) choice->addCase(builder.getInt32(index), exit);
        }
    }
    for (auto* exit : exits_) {
        for (auto& phi : exit->phis()) phi.addIncoming(results[slotOf_.lookup(&phi)], block);
    }
    return block;
}

}
