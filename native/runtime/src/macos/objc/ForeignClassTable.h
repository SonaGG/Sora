#pragma once

#include "ForeignClass.h"

namespace sora {

class ForeignClassTable {
public:
    void add(const ForeignClass& entry);

    const ForeignClass* of(Class cls) const {
        for (; cls; cls = class_getSuperclass(cls)) {
            if (auto* entry = find(cls)) return entry;
        }
        return nullptr;
    }

    const ForeignClass* of(id object) const { return of(object_getClass(object)); }

private:
    static constexpr size_t kInitialCapacity = 64;

    struct Slots {
        size_t capacity;
        ForeignClass* entries[];

        ForeignClass** locate(Class cls);
    };

    const ForeignClass* find(Class cls) const {
        auto* slots = __atomic_load_n(&slots_, __ATOMIC_ACQUIRE);
        return slots ? __atomic_load_n(slots->locate(cls), __ATOMIC_ACQUIRE) : nullptr;
    }

    void grow();

    Slots* slots_;
    size_t count_;
};

inline ForeignClass** ForeignClassTable::Slots::locate(Class cls) {
    auto address = reinterpret_cast<uintptr_t>(cls);
    for (auto index = (address >> 4 ^ address >> 12) & (capacity - 1);; index = (index + 1) & (capacity - 1)) {
        auto* entry = __atomic_load_n(&entries[index], __ATOMIC_ACQUIRE);
        if (!entry || entry->cls == cls) return &entries[index];
    }
}

extern ForeignClassTable foreignClasses;

}
