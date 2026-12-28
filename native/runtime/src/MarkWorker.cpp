#include "MarkWorker.h"

#include "Heap.h"

namespace sora {

void MarkWorker::initialize(Marker& marker, ChunkSpace& space) {
    marker_ = &marker;
    space_ = &space;
    pending_.initialize();
}

void MarkWorker::clear() {
    pending_.clear();
    for (auto& entry : upcoming_) entry = 0;
}

void MarkWorker::mark(Object* object) {
    if (space_->isMarkable(object) && space_->marks().mark(object)) pending_.push(entryOf(object, 0));
}

void MarkWorker::drain() {
    uint32_t empty = 0;
    for (uint32_t count = 1; empty < kLookahead; ++count) {
        auto entry = pending_.pop();
        if (entry) __builtin_prefetch(objectOf(entry));
        auto& slot = upcoming_[position_++ % kLookahead];
        auto next = slot;
        slot = entry;
        empty = entry || next ? 0 : empty + 1;
        if (next) visit(next);
        if (count % kCheckInterval == 0 && !marker_->shouldContinue(*this)) return;
    }
}

void MarkWorker::visit(uint64_t entry) {
    auto* object = objectOf(entry);
    auto slice = static_cast<uint32_t>(entry >> 32);
    auto* info = object->typeInfo();
    if (!slice) {
        ++visited_;
        size_t size = object->size(info);
        space_->marks().markLines(object, size < Chunk::kUnit ? size : kObjectAlignment);
        for (uint32_t index = 0; index < info->referenceCount; ++index) visitReference(*object->field(info->referenceOffsets()[index]));
        if (info->isWeak()) heap.addMarkedWeak(object);
    }
    if (info->elementsAreReferences()) visitElements(object, info, slice);
}

void MarkWorker::visitElements(Object* object, const TypeInfo* info, uint32_t slice) {
    auto* elements = object->field(info->instanceSize);
    uint32_t count = object->elementCount();
    uint32_t start = slice * kSlice;
    uint32_t end = count - start > kSlice ? start + kSlice : count;
    if (end < count) pending_.push(entryOf(object, slice + 1));
    for (uint32_t index = start; index < end; ++index) visitReference(elements[index]);
}

}
