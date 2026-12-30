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
    bool refill(size_t size);
    void poison();
    void clear() { selectRegion(memory_); }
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
    static constexpr size_t kLocalBufferSize = size_t{32} << 10;

    bool extend(size_t size, uint8_t*& begin, uint8_t*& end);
    void selectRegion(uint8_t* start);
    bool skipHole();

    Mutex mutex_;
    ReservedList<Hole> holes_;
    uint8_t* memory_;
    size_t size_;
    size_t minimum_;
    size_t committed_;
    uint8_t* cursor_;
    uint8_t* region_;
    uint8_t* regionEnd_;
};

}
