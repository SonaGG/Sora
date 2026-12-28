#pragma once

#include "Mutex.h"
#include "Object.h"

namespace sora {

struct Chunk {
    Chunk* next;
    uint8_t* top;
    size_t size;

    static constexpr size_t kUnit = size_t{1} << 20;
    static constexpr size_t kHeaderSize = 64;

    uint8_t* begin() { return reinterpret_cast<uint8_t*>(this) + kHeaderSize; }
    uint8_t* end() { return reinterpret_cast<uint8_t*>(this) + size; }
};

class ChunkSpace {
public:
    void initialize(uint8_t* base, size_t size);
    uint8_t* allocate(size_t size);
    Object* allocateLarge(size_t size);
    void retain(const void* address);
    Chunk* addChunk();

    template <typename Visit>
    void beginFullCollection(Visit visitRetained) {
        condemn();
        for (auto* chunk = first_; chunk; chunk = chunk->next) visitRetained(chunk->begin(), chunk->top);
    }

    void finishFullCollection();
    bool isCondemned(const void* address) const { return stateOf(address) == kCondemned; }
    bool isLarge(const void* address) const { return stateOf(address) == kLarge; }
    size_t usedBytes() const { return usedUnits_ * Chunk::kUnit; }

private:
    static constexpr size_t kMaxUnits = size_t{1} << 15;
    enum State : uint8_t { kFree, kUsed, kCondemned, kLarge, kRetained, kPooled };
    static constexpr size_t kMinimumPool = 8;

    Chunk* acquire(size_t units, State state);
    Chunk* takePooled();
    void recycle(Chunk* chunk);
    void release(Chunk* chunk);
    void trimPool();
    size_t unitOf(const void* address) const { return static_cast<size_t>(static_cast<const uint8_t*>(address) - base_) / Chunk::kUnit; }
    State stateOf(const void* address) const {
        size_t unit = unitOf(address);
        return unit < unitCount_ ? static_cast<State>(states_[unit]) : kFree;
    }
    size_t findUnits(size_t units);
    void condemn();
    void add(Chunk* chunk);

    Mutex mutex_;
    uint8_t* base_;
    size_t unitCount_;
    size_t usedUnits_;
    size_t searchStart_;
    Chunk* first_;
    Chunk* current_;
    Chunk* condemned_;
    Chunk* large_;
    Chunk* pool_;
    size_t pooledUnits_;
    uint8_t states_[kMaxUnits];
};

}
