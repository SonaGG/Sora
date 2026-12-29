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
    void initialize() {
        slots_.initialize();
        fresh_.initialize();
    }
    ReferenceSlot* create(Object* object, uint32_t count);
    void dispose(ReferenceSlot* slot);

    template <typename Visit>
    void visitStrong(Visit visit) {
        for (size_t index = 0; index < slots_.size(); ++index) {
            auto& slot = slots_[index];
            if (slot.count) slot.object = visit(slot.object);
        }
    }

    template <typename Visit>
    void visitFreshStrong(Visit visit) {
        for (size_t index = 0; index < fresh_.size(); ++index) {
            if (fresh_[index]->count) fresh_[index]->object = visit(fresh_[index]->object);
        }
    }

    template <typename Survivor>
    void updateWeak(Survivor survivor) {
        for (size_t index = 0; index < slots_.size(); ++index) update(slots_[index], survivor);
    }

    template <typename Survivor>
    void updateFreshWeak(Survivor survivor) {
        for (size_t index = 0; index < fresh_.size(); ++index) update(*fresh_[index], survivor);
    }

    template <typename Keep>
    void retainFresh(Keep keep) {
        size_t count = 0;
        for (size_t index = 0; index < fresh_.size(); ++index) {
            if (keep(fresh_[index]->object)) fresh_[count++] = fresh_[index];
        }
        fresh_.shrink(count);
    }

private:
    template <typename Survivor>
    static void update(ReferenceSlot& slot, Survivor survivor) {
        if (slot.isUsed && !slot.count && slot.object) slot.object = survivor(slot.object);
    }

    Mutex mutex_;
    ReservedList<ReferenceSlot> slots_;
    ReservedList<ReferenceSlot*> fresh_;
    ReferenceSlot* free_;
};

}
