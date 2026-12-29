#include "ReferenceTable.h"

namespace sora {

ReferenceSlot* ReferenceTable::create(Object* object, uint32_t count) {
    MutexGuard guard(mutex_);
    auto* slot = free_;
    if (slot) {
        free_ = slot->nextFree;
    } else {
        slots_.push({});
        slot = &slots_[slots_.size() - 1];
    }
    *slot = {object, nullptr, count, true};
    fresh_.push(slot);
    return slot;
}

void ReferenceTable::dispose(ReferenceSlot* slot) {
    MutexGuard guard(mutex_);
    *slot = {nullptr, free_, 0, false};
    free_ = slot;
}

}
