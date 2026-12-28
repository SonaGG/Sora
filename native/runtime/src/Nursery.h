#pragma once

#include "Mutex.h"
#include "ReservedList.h"

namespace sora {

class Nursery {
public:
    static constexpr size_t kSize = size_t{4} << 20;

    void initialize(uint8_t* memory);
    bool contains(const void* address) const { return static_cast<size_t>(static_cast<const uint8_t*>(address) - memory_) < kSize; }
    bool refill(size_t size);
    void clear(bool poisons);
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
    void poison();

    Mutex mutex_;
    ReservedList<Hole> holes_;
    uint8_t* memory_;
    uint8_t* cursor_;
    uint8_t* region_;
    uint8_t* regionEnd_;
};

}
