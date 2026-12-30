#pragma once

#include "Mutex.h"
#include "ReservedList.h"

namespace sora {

class Nursery {
public:
    static constexpr size_t kShare = size_t{4} << 20;
    static constexpr size_t kReservation = size_t{64} << 20;

    void initialize(uint8_t* memory);
    bool contains(const void* address) const { return static_cast<size_t>(static_cast<const uint8_t*>(address) - memory_) < kReservation; }
    size_t size() const { return size_; }
    bool refill(size_t size);
    void poison();
    void clear() { selectRegion(memory_); }
    void adapt(size_t survivingBytes, int64_t pause);
    void resize(size_t threads);
    void setMinimum(size_t bytes) { __atomic_store_n(&minimum_, bytes, __ATOMIC_RELAXED); }
    void clearHoles() { holes_.clear(); }
    void addHole(uint8_t* begin, uint8_t* end) { holes_.push({begin, end}); }

private:
    struct Hole {
        uint8_t* begin;
        uint8_t* end;
    };

    static constexpr int kPoison = 0xDB;
    static constexpr size_t kLargestGrowth = size_t{32} << 20;
    static constexpr size_t kCrowdedShare = 3;
    static constexpr size_t kIdleShare = 16;
    static constexpr int64_t kShortPause = 2'000'000;
    static constexpr int64_t kLongPause = 4'000'000;
    static constexpr int kPatience = 8;
    static constexpr size_t kLocalBufferSize = size_t{32} << 10;

    bool extend(size_t size, uint8_t*& begin, uint8_t*& end);
    void selectRegion(uint8_t* start);
    bool skipHole();

    Mutex mutex_;
    ReservedList<Hole> holes_;
    uint8_t* memory_;
    size_t size_;
    size_t minimum_;
    size_t wanted_;
    int excesses_;
    size_t committed_;
    uint8_t* cursor_;
    uint8_t* region_;
    uint8_t* regionEnd_;
};

}
