#include "PartialObject.h"

#include "Allocations.h"
#include "CollectionPoints.h"
#include "Contexts.h"
#include "EscapeQueries.h"
#include "Format.h"
#include "llvm/IR/CFG.h"
#include "llvm/IR/Instructions.h"

namespace sora {

namespace {

constexpr int64_t kStateOffset = 4;
constexpr int64_t kFirstField = 8;
constexpr uint64_t kSavedShare = 10;
constexpr size_t kMostPoints = 4;

llvm::Instruction* placeOf(const llvm::Use& use) {
    auto* user = llvm::cast<llvm::Instruction>(use.getUser());
    auto* phi = llvm::dyn_cast<llvm::PHINode>(user);
    return phi ? phi->getIncomingBlock(use)->getTerminator() : user;
}

}

PartialObject::PartialObject(llvm::CallInst& allocation, const llvm::DominatorTree& dominators)
    : allocation_(allocation), origin_(allocation.getParent()), layout_(allocation.getDataLayout()), dominators_(dominators) {}

bool PartialObject::isWorthDelaying(const llvm::BlockFrequencyInfo& frequencies) {
    if (!collect()) return false;
    findLiveBlocks();
    if (!findPoints()) return false;
    uint64_t created = 0;
    for (auto* point : points_) created = llvm::SaturatingAdd(created, frequencies.getBlockFreq(point->getParent()).getFrequency());
    uint64_t original = frequencies.getBlockFreq(origin_).getFrequency();
    return created < original - original / kSavedShare;
}

bool PartialObject::collect() {
    llvm::SmallVector<std::pair<llvm::Instruction*, int64_t>, 8> pending{{&allocation_, 0}};
    while (!pending.empty()) {
        auto [value, offset] = pending.pop_back_val();
        derived_.push_back(value);
        for (auto& use : value->uses()) {
            auto* user = llvm::cast<llvm::Instruction>(use.getUser());
            auto* address = llvm::dyn_cast<llvm::GetElementPtrInst>(user);
            llvm::APInt distance(64, 0);
            if (address && value->getType()->getPointerAddressSpace() == kManagedAddressSpace && address->accumulateConstantOffset(layout_, distance)) {
                pending.push_back({address, offset + distance.getSExtValue()});
            } else if (offset == 0 && isCallTo(*user, kEncodeName)) {
                pending.push_back({user, offset});
            } else {
                add(use, offset);
            }
        }
    }
    refine();
    return isSplittable_ && !comparesItself() && areFieldsApart();
}

void PartialObject::add(llvm::Use& use, int64_t offset) {
    auto kind = kindOf(use, offset);
    auto* user = use.getUser();
    if (kind == Kind::Access && offset >= kFirstField) {
        auto* type = llvm::getLoadStoreType(user);
        bool isStore = llvm::isa<llvm::StoreInst>(user);
        auto* tag = llvm::cast<llvm::Instruction>(user)->getMetadata(llvm::LLVMContext::MD_tbaa);
        auto& field = fields_.insert({offset, Field{type, tag, false}}).first->second;
        isSplittable_ &= field.type == type;
        auto* stored = isStore ? llvm::cast<llvm::StoreInst>(user)->getValueOperand() : nullptr;
        if (isStore) field.context = !field.isStored && isContext(*stored) ? stored : nullptr;
        field.isStored |= isStore;
    }
    references_.push_back({&use, placeOf(use), offset, kind});
}

void PartialObject::refine() {
    for (auto& reference : references_) {
        if (reference.kind != Kind::Query && isGuarded(*reference.use, queries_, dominators_)) reference.kind = Kind::Guarded;
    }
}

PartialObject::Kind PartialObject::kindOf(llvm::Use& use, int64_t offset) {
    auto* user = use.getUser();
    if (auto* load = llvm::dyn_cast<llvm::LoadInst>(user)) {
        if (offset >= kFirstField) return load->isSimple() ? Kind::Access : Kind::Escape;
        return !load->isVolatile() && load->getType()->isIntegerTy(32) ? Kind::Access : Kind::Escape;
    }
    if (auto* store = llvm::dyn_cast<llvm::StoreInst>(user)) {
        bool isTarget = use.getOperandNo() == store->getPointerOperandIndex();
        return isTarget && store->isSimple() && offset >= kFirstField ? Kind::Access : Kind::Escape;
    }
    if (auto* comparison = llvm::dyn_cast<llvm::ICmpInst>(user)) return comparison->isEquality() && offset == 0 ? Kind::Comparison : Kind::Escape;
    if (isCallTo(*user, kEscapedName) && offset == 0) {
        queries_.push_back(llvm::cast<llvm::CallInst>(user));
        return Kind::Query;
    }
    bool isBarrier = isCallTo(*user, kReclaimName) || isCallTo(*user, kRememberName) || isCallTo(*user, kRememberElementName);
    return isBarrier && use.getOperandNo() == 0 ? Kind::Barrier : Kind::Escape;
}

bool PartialObject::comparesItself() const {
    return llvm::any_of(references_, [&](const Reference& reference) {
        if (reference.kind != Kind::Comparison) return false;
        auto* other = reference.use->getUser()->getOperand(1 - reference.use->getOperandNo());
        return llvm::is_contained(derived_, other);
    });
}

bool PartialObject::areFieldsApart() const {
    llvm::SmallVector<std::pair<int64_t, int64_t>, 8> ranges;
    for (auto& [offset, field] : fields_) ranges.push_back({offset, offset + static_cast<int64_t>(layout_.getTypeStoreSize(field.type).getFixedValue())});
    llvm::sort(ranges);
    for (size_t index = 1; index < ranges.size(); ++index) {
        if (ranges[index].first < ranges[index - 1].second) return false;
    }
    return true;
}

void PartialObject::findLiveBlocks() {
    llvm::SmallVector<llvm::BasicBlock*, 16> pending;
    auto reach = [&](llvm::BasicBlock* block) {
        if (block != origin_ && live_.insert(block).second) pending.push_back(block);
    };
    for (auto& reference : references_) {
        if (reference.kind != Kind::Query && reference.kind != Kind::Guarded) reach(reference.place->getParent());
    }
    while (!pending.empty()) {
        for (auto* previous : llvm::predecessors(pending.pop_back_val())) reach(previous);
    }
}

bool PartialObject::findPoints() {
    for (auto& reference : references_) {
        if (reference.kind == Kind::Escape) places_.insert(reference.place);
    }
    do {
        findRealBlocks();
        findEntries();
        if (points_.size() > kMostPoints) return false;
    } while (advance());
    auto isLive = [&](llvm::Instruction* place) { return live_.contains(place->getParent()); };
    return llvm::all_of(points_, [&](auto* point) { return mayCollectAt(*point, &allocation_); }) && llvm::all_of(places_, isLive);
}

void PartialObject::findRealBlocks() {
    escapes_.clear();
    real_.clear();
    llvm::SmallVector<llvm::BasicBlock*, 16> pending;
    for (auto* place : places_) {
        auto*& first = escapes_[place->getParent()];
        if (!first) pending.push_back(place->getParent());
        if (!first || place->comesBefore(first)) first = place;
    }
    while (!pending.empty()) {
        for (auto* next : llvm::successors(pending.pop_back_val())) {
            if (live_.contains(next) && real_.insert(next).second) pending.push_back(next);
        }
    }
}

void PartialObject::findEntries() {
    points_.clear();
    for (auto& [block, first] : escapes_) {
        if (!real_.contains(block)) points_.insert(first);
    }
    for (auto& block : *origin_->getParent()) {
        if (!real_.contains(&block)) continue;
        for (auto* previous : llvm::predecessors(&block)) {
            if (!real_.contains(previous) && !escapes_.contains(previous)) points_.insert(previous->getTerminator());
        }
    }
}

bool PartialObject::advance() {
    bool isChanged = false;
    for (auto* point : points_) {
        if (mayCollectAt(*point, &allocation_)) continue;
        for (auto* boundary : boundariesBefore(*point)) isChanged |= places_.insert(boundary);
    }
    return isChanged;
}

bool PartialObject::isReal(const llvm::Instruction& place) const {
    if (real_.contains(place.getParent())) return true;
    auto* first = escapes_.lookup(place.getParent());
    return first && !place.comesBefore(first);
}

void PartialObject::delay(llvm::SmallVectorImpl<llvm::AllocaInst*>& slots) {
    llvm::IRBuilder<> entry(&*allocation_.getFunction()->getEntryBlock().getFirstInsertionPt());
    llvm::IRBuilder<> start(&allocation_);
    pointer_ = entry.CreateAlloca(allocation_.getType());
    slots.push_back(pointer_);
    start.CreateStore(llvm::Constant::getNullValue(allocation_.getType()), pointer_);
    for (auto& [offset, field] : fields_) {
        field.slot = entry.CreateAlloca(field.type);
        start.CreateStore(llvm::Constant::getNullValue(field.type), field.slot);
        slots.push_back(field.slot);
    }
    for (auto* point : points_) create(*point);
    for (auto& reference : references_) rewrite(reference);
    for (auto* value : llvm::reverse(derived_)) {
        value->replaceAllUsesWith(llvm::PoisonValue::get(value->getType()));
        value->eraseFromParent();
    }
}

void PartialObject::create(llvm::Instruction& point) {
    llvm::IRBuilder<> builder(&point);
    llvm::DenseMap<int64_t, llvm::Value*> contexts;
    for (auto& [offset, field] : fields_) {
        if (field.context) contexts[offset] = copyContext(builder, *field.context);
    }
    auto* object = llvm::cast<llvm::CallInst>(allocation_.clone());
    builder.Insert(object);
    for (auto& [offset, field] : fields_) {
        if (!field.isStored) continue;
        auto* context = contexts.lookup(offset);
        auto* value = context ? context : builder.CreateLoad(field.type, field.slot);
        auto* address = builder.CreateConstInBoundsGEP1_64(builder.getInt8Ty(), object, offset);
        builder.CreateStore(value, address)->setMetadata(llvm::LLVMContext::MD_tbaa, field.tag);
    }
    builder.CreateStore(object, pointer_);
}

void PartialObject::rewrite(const Reference& reference) {
    auto* load = llvm::dyn_cast<llvm::LoadInst>(reference.use->getUser());
    if (load && reference.kind == Kind::Access && reference.offset == 0) {
        load->replaceAllUsesWith(llvm::IRBuilder<>(load).CreatePtrToInt(allocation_.getArgOperand(0), load->getType()));
        load->eraseFromParent();
        return;
    }
    if (reference.kind == Kind::Query) return answer(*llvm::cast<llvm::CallInst>(reference.use->getUser()));
    reference.kind == Kind::Guarded || isReal(*reference.place) ? useReal(reference) : useVirtual(reference);
}

void PartialObject::answer(llvm::CallInst& query) {
    llvm::IRBuilder<> builder(&query);
    query.replaceAllUsesWith(builder.CreateIsNotNull(builder.CreateLoad(allocation_.getType(), pointer_)));
    query.eraseFromParent();
}

void PartialObject::useReal(const Reference& reference) {
    llvm::IRBuilder<> builder(reference.place);
    if (!llvm::isa<llvm::PHINode>(reference.use->getUser())) return reference.use->set(rebuild(builder, reference.use->get()));
    auto*& value = incoming_[{reference.place->getParent(), reference.use->get()}];
    if (!value) value = rebuild(builder, reference.use->get());
    reference.use->set(value);
}

void PartialObject::useVirtual(const Reference& reference) {
    auto* user = llvm::cast<llvm::Instruction>(reference.use->getUser());
    llvm::IRBuilder<> builder(user);
    if (auto* comparison = llvm::dyn_cast<llvm::ICmpInst>(user)) {
        bool isDifferent = comparison->getPredicate() == llvm::CmpInst::ICMP_NE;
        comparison->replaceAllUsesWith(llvm::ConstantInt::getBool(comparison->getType(), isDifferent));
    } else if (auto* store = llvm::dyn_cast<llvm::StoreInst>(user)) {
        builder.CreateStore(store->getValueOperand(), fields_.find(reference.offset)->second.slot);
    } else if (auto* load = llvm::dyn_cast<llvm::LoadInst>(user)) {
        bool isState = reference.offset == kStateOffset;
        load->replaceAllUsesWith(isState ? builder.getInt32(0) : static_cast<llvm::Value*>(builder.CreateLoad(load->getType(), fields_.find(reference.offset)->second.slot)));
    }
    user->eraseFromParent();
}

llvm::Value* PartialObject::rebuild(llvm::IRBuilder<>& builder, llvm::Value* value) {
    if (value == &allocation_) return builder.CreateLoad(allocation_.getType(), pointer_);
    auto* copy = llvm::cast<llvm::Instruction>(value)->clone();
    copy->setOperand(0, rebuild(builder, copy->getOperand(0)));
    return builder.Insert(copy);
}

}
