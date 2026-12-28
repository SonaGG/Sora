#pragma once

#include "Object.h"
#include "StackMap.h"

namespace flint {

class Heap {
public:
    void initialize(size_t spaceSize);
    Object* allocate(TypeInfo* type, uint32_t elementCount);
    void collect();
    void setStress(bool enabled) { stress_ = enabled; }
    uint64_t collectionCount() const { return collections_; }

private:
    static void visitRoot(void* heap, uintptr_t* slot);
    bool contains(const void* address) const { return address >= current_ && address < current_ + spaceSize_; }
    Object* evacuate(Object* object);
    void scan(uint8_t* from);

    StackMapTable stackMaps_;
    uint8_t* current_ = nullptr;
    uint8_t* reserve_ = nullptr;
    uint8_t* top_ = nullptr;
    uint8_t* limit_ = nullptr;
    size_t spaceSize_ = 0;
    uint64_t collections_ = 0;
    bool stress_ = false;
};

extern Heap heap;

}
