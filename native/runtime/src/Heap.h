#pragma once

#include "ChunkSpace.h"
#include "Cleaners.h"
#include "CollectionLog.h"
#include "DirtySlices.h"
#include "Marker.h"
#include "Nursery.h"
#include "PinTable.h"
#include "ReferenceTable.h"
#include "RememberedSet.h"
#include "StackMap.h"
#include "Tracing.h"
#include "WeakReferences.h"

namespace sora {

class Heap {
public:
    static constexpr size_t kReservation = size_t{8} << 30;

    void initialize();
    Object* allocate(TypeInfo* type, uint32_t elementCount);
    void remember(Object* object);
    void remember(Object* array, const CompressedReference* begin, size_t count);
    void keep(Object* object) { marker_.add(object); }
    Object* pin(Object* object);
    void unpin(Object* object);
    ReferenceTable& references() { return references_; }
    Cleaners& cleaners() { return cleaners_; }
    ChunkSpace& oldSpace() { return old_; }
    Tracing& tracing() { return tracing_; }
    WeakReferences& weakReferences() { return weakReferences_; }
    Object* survivor(Object* object);
    void retain(Object* object);
    bool isYoung(const void* address) const { return nursery_.contains(address); }
    bool isFull() const { return full_; }
    bool examinesOld() const { return full_ || sweeping_; }
    void addMarkedWeak(Object* object) {
        MutexGuard guard(retainedMutex_);
        markedWeak_.push(object);
    }

    enum Step { kWeakReferences, kCleaners, kSteps };
    void afterMarking(Step step, void (*action)(Heap&)) { __atomic_store_n(&afterMarking_[step], action, __ATOMIC_RELAXED); }

    bool contains(const void* address) const {
        return static_cast<size_t>(static_cast<const uint8_t*>(address) - base_) < kReservation;
    }
    void collectFully();
    CollectionLog& log() { return log_; }
    size_t fullThreshold() const { return fullThreshold_; }
    void setFullThreshold(size_t bytes) { fullThreshold_ = bytes; }
    void setStress(bool enabled);
    uint32_t identityHash(Object* object);
    int64_t youngCollections() const { return youngCollections_; }
    int64_t fullCollections() const { return fullCollections_; }

private:
    static constexpr int kAttempts = 3;
    static constexpr size_t kLargeObjectSize = size_t{128} << 10;
    static constexpr size_t kYoungLargeLimit = size_t{32} << 20;
    static constexpr size_t kSharedListSize = 4096;
    static constexpr size_t kPinnedNurseryLimit = Nursery::kShare / 8;
    static constexpr size_t kMinimumFullThreshold = size_t{64} << 20;
    static constexpr size_t kMinimumHeadroom = size_t{128} << 20;
    static constexpr size_t kConcurrentMinimum = size_t{96} << 20;

    uint8_t* allocateYoung(size_t size);
    Object* allocateLarge(size_t size);
    Object* allocateOld(size_t size);
    void releasePins();
    void collect();
    void collectStopped();
    void prepareFull();
    void finishFull();
    void collectNursery();
    void advanceMarking();
    void startMarking();
    void finishMarking();
    void examine();
    bool shouldCompact() const;
    size_t headroom() const { return fullThreshold_ / 2 > kMinimumHeadroom ? fullThreshold_ / 2 : kMinimumHeadroom; }
    size_t limit() const { return marker_.isActive() ? fullThreshold_ + headroom() : fullThreshold_; }
    void resetThreshold();
    void visitRoots();
    void visitRemembered();

    Mutex retainedMutex_;
    Mutex pinMutex_;
    StackMapTable stackMaps_;
    ChunkSpace old_;
    RememberedSet remembered_;
    DirtySlices dirty_;
    ObjectList retained_;
    Tracing tracing_;
    Marker marker_;
    CollectionLog log_;
    ObjectList markedWeak_;
    PinTable pins_;
    Nursery nursery_;
    ReferenceTable references_;
    WeakReferences weakReferences_;
    Cleaners cleaners_;
    void (*afterMarking_[kSteps])(Heap&);
    uint8_t* base_;
    size_t pinnedNurseryBytes_;
    size_t fullThreshold_;
    uint32_t hashSeed_;
    int64_t youngCollections_;
    int64_t fullCollections_;
    int64_t compactions_;
    bool full_;
    bool fullRequested_;
    bool stress_;
    bool sweeping_;
};

extern Heap heap;

}
