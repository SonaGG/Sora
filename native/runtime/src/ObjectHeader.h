#pragma once

#include <cstdint>

namespace sora {

struct Object;
struct TypeInfo;

struct alignas(8) ObjectHeader {
    uint32_t type;
    uint32_t state;

    static ObjectHeader forwarding(const Object* target);

    bool isForwarded() const;
    Object* forwardee() const;
    TypeInfo* typeInfo() const { return reinterpret_cast<TypeInfo*>(static_cast<uintptr_t>(type)); }
};

}
