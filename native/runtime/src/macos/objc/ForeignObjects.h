#pragma once

#include "Heap.h"
#include "ReleaseQueue.h"
#include "SharedList.h"

namespace sora {

class ForeignObjects {
public:
    enum Owned : uintptr_t { kObject = 0, kWeakCell = 2 };

    void add(Object* object, Owned owned);
    void releasePending();

private:
    static constexpr size_t kYoungLimit = 4096;
    static constexpr size_t kMinimumOldLimit = 4096;
    static constexpr uintptr_t kMadeOnMain = 1;
    static constexpr uintptr_t kTraits = kMadeOnMain | kWeakCell;

    static void update(Heap& heap);
    static void settle();
    static Object* objectOf(uintptr_t entry) { return reinterpret_cast<Object*>(entry & ~kTraits); }
    static uintptr_t moved(uintptr_t entry, Object* object) { return reinterpret_cast<uintptr_t>(object) | (entry & kTraits); }
    void updateYoung(Heap& heap);
    void updateOld(Heap& heap);
    void collect(uintptr_t entry);

    SharedList<uintptr_t> young_;
    ReservedList<uintptr_t> old_;
    ReleaseQueue fromMain_;
    ReleaseQueue fromOthers_;
    size_t oldLimit_;
};

extern ForeignObjects foreignObjects;

}
