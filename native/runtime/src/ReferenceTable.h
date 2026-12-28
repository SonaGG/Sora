#pragma once

#include "Mutex.h"
#include "ReservedList.h"

namespace sora {

struct ReferenceSlot {
    Object* object;
    ReferenceSlot* nextFree;
    uint32_t count;
    bool isUsed;
};

class ReferenceTable {
public:
    void initialize() { slots_.initialize(); }
    ReferenceSlot* create(Object* object, uint32_t count);
    void dispose(ReferenceSlot* slot);

    template <typename Visit>
    void visitStrong(Visit visit) {
        for (size_t index = 0; index < slots_.size(); ++index) {
            auto& slot = slots_[index];
            if (slot.count) slot.object = visit(slot.object);
        }
    }

    template <typename Survivor>
    void updateWeak(Survivor survivor) {
        for (size_t index = 0; index < slots_.size(); ++index) {
            auto& slot = slots_[index];
            if (slot.isUsed && !slot.count && slot.object) slot.object = survivor(slot.object);
        }
    }

private:
    Mutex mutex_;
    ReservedList<ReferenceSlot> slots_;
    ReferenceSlot* free_;
};

}
