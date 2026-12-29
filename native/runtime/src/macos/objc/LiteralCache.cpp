#include "LiteralCache.h"

#include "ForeignStrings.h"

namespace sora {

LiteralCache literalCache;

id LiteralCache::find(String* literal) {
    auto key = reinterpret_cast<uintptr_t>(literal);
    auto first = key >> 3 ^ key >> 13;
    for (size_t probe = 0; probe < kProbes; ++probe) {
        auto& entry = entries_[(first + probe) % kCapacity];
        auto found = __atomic_load_n(&entry.literal, __ATOMIC_ACQUIRE);
        if (found == key) return objc_retain(entry.value);
        if (!found && __atomic_compare_exchange_n(&entry.literal, &found, kReserved, false, __ATOMIC_ACQUIRE, __ATOMIC_RELAXED)) {
            return objc_retain(fill(entry, literal));
        }
    }
    return createForeignString(literal);
}

id LiteralCache::fill(Entry& entry, String* literal) {
    entry.value = createForeignString(literal);
    __atomic_store_n(&entry.literal, reinterpret_cast<uintptr_t>(literal), __ATOMIC_RELEASE);
    return entry.value;
}

}
