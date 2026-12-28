#pragma once

#include "ChunkSpace.h"
#include "ReservedList.h"

namespace sora {

class Marker;

class MarkWorker {
public:
    void initialize(Marker& marker, ChunkSpace& space);
    void mark(Object* object);
    void accept(uint64_t entry) { pending_.push(entry); }
    void drain();
    void clear();
    size_t pendingCount() const { return pending_.size(); }
    uint64_t takePending() { return pending_.pop(); }
    size_t visitedCount() const { return visited_; }
    void resetCount() { visited_ = 0; }
    Marker& marker() { return *marker_; }

private:
    static constexpr uint32_t kSlice = 1024;
    static constexpr uint32_t kCheckInterval = 256;
    static constexpr uint32_t kLookahead = 16;

    static uint64_t entryOf(Object* object, uint32_t slice) { return static_cast<uint64_t>(slice) << 32 | compress(object); }
    static Object* objectOf(uint64_t entry) { return decompress<Object>(static_cast<CompressedReference>(entry)); }
    void visit(uint64_t entry);
    void visitElements(Object* object, const TypeInfo* info, uint32_t slice);
    void visitReference(const CompressedReference& reference) { mark(decompress<Object>(__atomic_load_n(&reference, __ATOMIC_RELAXED))); }

    Marker* marker_;
    ChunkSpace* space_;
    ReservedList<uint64_t> pending_;
    uint64_t upcoming_[kLookahead];
    uint32_t position_;
    size_t visited_;
};

}
