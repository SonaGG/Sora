#pragma once

#include "ChunkSpace.h"
#include "Cleaners.h"
#include "Nursery.h"
#include "PinTable.h"
#include "ReferenceTable.h"
#include "RememberedSet.h"
#include "StackMap.h"
#include "WeakReferences.h"

namespace sora {

class Heap {
public:
    void initialize();
    Object* allocate(TypeInfo* type, uint32_t elementCount);
    void remember(Object* object);
    Object* pin(Object* object);
    void unpin(Object* object);
    ReferenceTable& references() { return references_; }
    Cleaners& cleaners() { return cleaners_; }
    WeakReferences& weakReferences() { return weakReferences_; }
    Object* survivor(Object* object);
    void retain(Object* object);
    bool isYoung(const void* address) const { return nursery_.contains(address); }
    bool isFull() const { return full_; }

    enum Step { kWeakReferences, kCleaners, kSteps };
    void afterMarking(Step step, void (*action)(Heap&)) { __atomic_store_n(&afterMarking_[step], action, __ATOMIC_RELAXED); }

    void collectFully();
    size_t fullThreshold() const { return fullThreshold_; }
    void setFullThreshold(size_t bytes) { fullThreshold_ = bytes; }
    void setStress(bool enabled);
    uint32_t identityHash(Object* object);
    int64_t youngCollections() const { return youngCollections_; }
    int64_t fullCollections() const { return fullCollections_; }

private:
    static constexpr size_t kReservation = size_t{8} << 30;
    static constexpr int kAttempts = 3;
    static constexpr size_t kLargeObjectSize = size_t{128} << 10;
    static constexpr size_t kPinnedNurseryLimit = Nursery::kSize / 8;
    static constexpr size_t kMinimumFullThreshold = size_t{64} << 20;

    static void visitRoot(void* heap, uintptr_t* slot);
    uint8_t* allocateYoung(size_t size);
    Object* allocateOld(size_t size);
    void releasePins();
    void collect();
    void collectStopped();
    void visitRoots();
    void trace();
    void scanStatics();
    void scan(Object* object);
    Object* forward(Object* object);
    Object* evacuate(Object* object);
    bool contains(const void* address) const {
        return static_cast<size_t>(static_cast<const uint8_t*>(address) - base_) < kReservation;
    }

    Mutex oldMutex_;
    Mutex pinMutex_;
    StackMapTable stackMaps_;
    ChunkSpace old_;
    RememberedSet remembered_;
    ObjectList retained_;
    ObjectList pending_;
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
    bool full_;
    bool fullRequested_;
    bool stress_;
    bool sawPinned_;
};

extern Heap heap;

}
