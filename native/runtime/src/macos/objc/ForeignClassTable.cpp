#include "ForeignClassTable.h"

#include "Platform.h"

namespace sora {

void ForeignClassTable::add(const ForeignClass& entry) {
    if (!slots_ || count_ * 2 >= slots_->capacity) grow();
    auto* copy = static_cast<ForeignClass*>(allocateNative(sizeof(ForeignClass)));
    if (!copy) fail("out of memory");
    *copy = entry;
    __atomic_store_n(slots_->locate(entry.cls), copy, __ATOMIC_RELEASE);
    ++count_;
}

void ForeignClassTable::grow() {
    auto capacity = slots_ ? slots_->capacity * 2 : kInitialCapacity;
    auto* slots = static_cast<Slots*>(allocateNative(sizeof(Slots) + capacity * sizeof(ForeignClass*)));
    if (!slots) fail("out of memory");
    slots->capacity = capacity;
    for (size_t index = 0; slots_ && index < slots_->capacity; ++index) {
        if (auto* entry = slots_->entries[index]) *slots->locate(entry->cls) = entry;
    }
    __atomic_store_n(&slots_, slots, __ATOMIC_RELEASE);
}

}
