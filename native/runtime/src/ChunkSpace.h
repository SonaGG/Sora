#pragma once

#include "Chunk.h"
#include "MarkMap.h"
#include "Mutex.h"

namespace sora {

class ChunkSpace {
public:
    void initialize(uint8_t* base, size_t size);
    uint8_t* allocate(size_t size);
    Object* allocateLarge(size_t size);
    size_t settleLarge();
    void retain(const void* address);

    void beginMarking();
    void cancelMarking();
    void finishMarking();
    void beginFullCollection();
    void finishFullCollection();
    Chunk* addChunk();
    void trimPool();
    Chunk* takeWithHoles();
    MarkMap& marks() { return marks_; }
    bool isCondemned(const void* address) const { return stateOf(address) == kCondemned; }
    bool isYoungLarge(const void* address) const { return youngLarge_ && stateOf(address) == kYoungLarge; }
    bool isLarge(const void* address) const { return stateOf(address) == kLarge; }
    bool staysInPlace(const void* address) const {
        auto state = stateOf(address);
        return state == kLarge || state == kRetained;
    }
    bool isMarkable(const void* address) const {
        auto state = stateOf(address);
        return state == kUsed || state == kLarge;
    }
    bool isLive(const void* address) const { return !isMarkable(address) || marks_.isMarked(address); }
    size_t reservedBytes() const { return usedUnits_ * Chunk::kUnit; }
    size_t usedBytes() const { return reservedBytes() - freeBytes_; }
    size_t youngLargeBytes() const { return youngLargeBytes_; }
    static size_t bytesOfLarge(size_t size) { return unitsOfLarge(size) * Chunk::kUnit; }

private:
    static constexpr size_t kMaxUnits = size_t{1} << 15;
    static constexpr size_t kMinimumHoles = Chunk::kUnit / 8;

    enum State : uint8_t { kFree, kUsed, kFresh, kCondemned, kLarge, kRetained, kPooled, kYoungLarge };
    static constexpr size_t kMinimumPool = 8;

    Chunk* acquire(size_t units, State state);
    Chunk* takePooled();
    void recycle(Chunk* chunk);
    void release(Chunk* chunk);
    size_t unitOf(const void* address) const { return static_cast<size_t>(static_cast<const uint8_t*>(address) - base_) / Chunk::kUnit; }
    State stateOf(const void* address) const {
        size_t unit = unitOf(address);
        return unit < unitCount_ ? static_cast<State>(__atomic_load_n(&states_[unit], __ATOMIC_RELAXED)) : kFree;
    }
    size_t findUnits(size_t units);
    void condemn();
    void sweep();
    void sweepLarge();
    static size_t unitsOfLarge(size_t size) { return (size + Chunk::kHeaderSize + Chunk::kUnit - 1) / Chunk::kUnit; }
    Chunk* reuseLarge(size_t units);
    void keepAllLarge();
    void keepLarge(Chunk* chunk);
    void releaseSpareLarge();
    void setState(Chunk* chunk, State state);
    void clearMarks();
    State stateOfNew() const { return isMarking_ ? kFresh : kUsed; }
    void add(Chunk* chunk);

    Mutex mutex_;
    MarkMap marks_;
    uint8_t* base_;
    size_t unitCount_;
    size_t usedUnits_;
    size_t searchStart_;
    Chunk* first_;
    Chunk* current_;
    Chunk* condemned_;
    Chunk* large_;
    Chunk* youngLarge_;
    Chunk* spareLarge_;
    size_t youngLargeBytes_;
    Chunk* withHoles_;
    size_t freeBytes_;
    bool isMarking_;
    Chunk* pool_;
    size_t pooledUnits_;
    uint8_t states_[kMaxUnits];
};

}
