#pragma once

#include "ChunkSpace.h"
#include "ObjectList.h"
#include "StackMap.h"

namespace sora {

class Heap {
public:
    void initialize();
    Object* allocate(TypeInfo* type, uint32_t elementCount);
    void remember(Object* object);
    void setStress(bool enabled);
    uint32_t identityHash(Object* object);
    int64_t youngCollections() const { return youngCollections_; }
    int64_t fullCollections() const { return fullCollections_; }

private:
    static constexpr size_t kReservation = size_t{8} << 30;
    static constexpr size_t kNurserySize = size_t{4} << 20;
    static constexpr int kPoison = 0xDB;
    static constexpr size_t kLocalBufferSize = size_t{32} << 10;
    static constexpr size_t kLargeObjectSize = size_t{128} << 10;
    static constexpr size_t kMinimumFullThreshold = size_t{64} << 20;

    static void visitRoot(void* heap, uintptr_t* slot);
    uint8_t* allocateYoung(size_t size);
    void resetNursery();
    void collect();
    void trace();
    void scanStatics();
    void scan(Object* object);
    Object* forward(Object* object);
    Object* evacuate(Object* object);
    bool contains(const void* address) const {
        return static_cast<size_t>(static_cast<const uint8_t*>(address) - nursery_) < kReservation;
    }
    bool isYoung(const void* address) const {
        return static_cast<size_t>(static_cast<const uint8_t*>(address) - nursery_) < kNurserySize;
    }

    StackMapTable stackMaps_;
    ChunkSpace old_;
    ObjectList remembered_;
    ObjectList pendingLarge_;
    uint8_t* nursery_;
    uint8_t* cursor_;
    size_t fullThreshold_;
    uint32_t hashSeed_;
    int64_t youngCollections_;
    int64_t fullCollections_;
    bool full_;
    bool stress_;
};

extern Heap heap;

}
