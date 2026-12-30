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
#include "YoungLog.h"

namespace sora {

class Heap {
public:
    static constexpr size_t kReservation = size_t{8} << 30;
    static constexpr size_t kMinimumReservation = size_t{1} << 27;
    static constexpr size_t kMinimumFullThreshold = size_t{64} << 20;

    void initialize();
    Object* allocate(TypeInfo* type, uint32_t elementCount);
    void remember(Object* object);
    void rememberElement(Object* array, const CompressedReference* element) {
        if (old_.isLarge(array) && dirty_.contains(element)) return;
        remember(array, element, 1);
    }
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

    enum Step { kWeakReferences, kCleaners, kForeignObjects, kSteps };
    void afterMarking(Step step, void (*action)(Heap&)) { __atomic_store_n(&afterMarking_[step], action, __ATOMIC_RELAXED); }

    bool contains(const void* address) const {
        return static_cast<size_t>(static_cast<const uint8_t*>(address) - base_) < reservation_;
    }
    void collectFully();
    void collectYoung() { collect(); }
    void reserveYoung(size_t bytes) { nursery_.setMinimum(bytes); }
    void requestMarking();
    void scheduleMarking() { __atomic_store_n(&markingRequested_, true, __ATOMIC_RELEASE); }
    void crowd() { __atomic_store_n(&isCrowded_, true, __ATOMIC_RELAXED); }
    bool isMarkingPending() const { return __atomic_load_n(&markingRequested_, __ATOMIC_ACQUIRE) || marker_.isActive(); }
    bool canAdvanceMarking() const { return !marker_.isActive() || marker_.isIdle(); }
    CollectionLog& log() { return log_; }
    YoungLog& youngLog() { return youngLog_; }
    size_t fullThreshold() const { return fullThreshold_; }
    void releaseForeignWith(void (*release)()) { __atomic_store_n(&releaseForeign_, release, __ATOMIC_RELAXED); }
    void releaseForeign() {
        if (auto release = __atomic_load_n(&releaseForeign_, __ATOMIC_RELAXED)) release();
    }
    void setGrowth(size_t (*growth)(size_t), size_t threshold) {
        growth_ = growth;
        fullThreshold_ = threshold;
    }
    void setStopsAtLimit(bool stops) { stopsAtLimit_ = stops; }
    size_t usedOldBytes() const { return old_.usedBytes(); }
    void setStress(bool enabled);
    uint32_t identityHash(Object* object);
    int64_t youngCollections() const { return youngCollections_; }
    int64_t fullCollections() const { return fullCollections_; }

private:
    static constexpr int kAttempts = 3;
    static constexpr int64_t kMinimumStressInterval = 8;
    static constexpr int64_t kStressedObjects = 1024;
    static constexpr int64_t kStressedBytes = int64_t{64} << 10;
    static constexpr size_t kLargeObjectSize = size_t{128} << 10;
    static constexpr size_t kYoungLargeLimit = size_t{32} << 20;
    static constexpr size_t kSharedListSize = 4096;
    static constexpr size_t kPinnedNurseryLimit = Nursery::kShare / 8;
    static constexpr size_t kMinimumHeadroom = size_t{128} << 20;
    static constexpr size_t kConcurrentMinimum = size_t{96} << 20;

    bool isCrowded() const { return cleaners_.isCrowded() || __atomic_load_n(&isCrowded_, __ATOMIC_RELAXED); }
    uint8_t* allocateYoung(size_t size);
    Object* allocateLarge(size_t size);
    Object* allocateOld(size_t size);
    void releasePins();
    void collect();
    void collectStopped();
    void prepareFull();
    void finishFull();
    int64_t stressInterval(int64_t objects) const;
    void collectNursery();
    void advanceMarking();
    void startMarking();
    void finishMarking();
    void examine();
    bool shouldCompact() const;
    size_t headroom() const { return stopsAtLimit_ ? 0 : fullThreshold_ / 2 > kMinimumHeadroom ? fullThreshold_ / 2 : kMinimumHeadroom; }
    size_t limit() const { return marker_.isActive() ? fullThreshold_ + headroom() : fullThreshold_; }
    void resetThreshold();
    void countSurvivors(size_t scannedBefore, size_t rescanned);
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
    YoungLog youngLog_;
    ObjectList markedWeak_;
    PinTable pins_;
    Nursery nursery_;
    ReferenceTable references_;
    WeakReferences weakReferences_;
    Cleaners cleaners_;
    void (*afterMarking_[kSteps])(Heap&);
    void (*releaseForeign_)();
    size_t (*growth_)(size_t);
    uint8_t* base_;
    size_t reservation_;
    size_t pinnedNurseryBytes_;
    size_t fullThreshold_;
    uint32_t hashSeed_;
    int64_t youngCollections_;
    int64_t fullCollections_;
    int64_t compactions_;
    int64_t lastCompaction_;
    int64_t stressInterval_;
    int64_t oldObjects_;
    bool full_;
    bool fullRequested_;
    bool markingRequested_;
    bool stopsAtLimit_;
    bool stress_;
    bool sweeping_;
    bool isCrowded_;
};

extern Heap heap;

}
