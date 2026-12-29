#include "NameCache.h"

#include "Heap.h"

namespace sora {

void NameCache::remember(Entry& entry, TypeInfo* type, String* name) {
    TypeInfo* empty = nullptr;
    if (!__atomic_compare_exchange_n(&entry.type, &empty, type, false, __ATOMIC_ACQ_REL, __ATOMIC_RELAXED)) return;
    __atomic_store_n(&entry.slot, heap.references().create(name, 1), __ATOMIC_RELEASE);
}

}
