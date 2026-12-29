#pragma once

#include "ReferenceTable.h"
#include "String.h"

namespace sora {

class NameCache {
public:
    template <typename Create>
    String* find(TypeInfo* type, Create create) {
        auto& entry = entries_[hash(type)];
        if (__atomic_load_n(&entry.type, __ATOMIC_ACQUIRE) == type) {
            auto* slot = __atomic_load_n(&entry.slot, __ATOMIC_ACQUIRE);
            return slot ? static_cast<String*>(slot->object) : create();
        }
        auto* name = create();
        remember(entry, type, name);
        return name;
    }

private:
    struct Entry {
        TypeInfo* type;
        ReferenceSlot* slot;
    };

    static constexpr unsigned kIndexBits = 8;

    static size_t hash(const TypeInfo* type) {
        return static_cast<uint32_t>(reinterpret_cast<uintptr_t>(type)) * 0x9E3779B1u >> (32 - kIndexBits);
    }

    static void remember(Entry& entry, TypeInfo* type, String* name);

    Entry entries_[size_t{1} << kIndexBits];
};

}
