#pragma once

#include "ObjectiveApi.h"
#include "String.h"

namespace sora {

class LiteralCache {
public:
    id find(String* literal);

private:
    static constexpr size_t kCapacity = 1024;
    static constexpr size_t kProbes = 8;
    static constexpr uintptr_t kReserved = 1;

    struct Entry {
        uintptr_t literal;
        id value;
    };

    static id fill(Entry& entry, String* literal);

    Entry entries_[kCapacity];
};

extern LiteralCache literalCache;

}
