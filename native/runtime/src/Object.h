#pragma once

#include <cstddef>
#include <cstdint>

namespace sora {

constexpr unsigned kReferenceShift = 3;
constexpr uintptr_t kAddressLimit = uintptr_t{1} << (32 + kReferenceShift);
constexpr size_t kObjectAlignment = 8;

struct TypeInfo {
    uint32_t instanceSize;
    uint32_t elementSize;
    uint32_t elementsAreReferences;
    uint32_t referenceCount;
    uint32_t referenceOffsets[];
};

using CompressedReference = uint32_t;

template <typename T>
T* decompress(CompressedReference reference) {
    return reinterpret_cast<T*>(static_cast<uintptr_t>(reference) << kReferenceShift);
}

inline CompressedReference compress(const void* address) {
    return static_cast<CompressedReference>(reinterpret_cast<uintptr_t>(address) >> kReferenceShift);
}

struct Object {
    CompressedReference type;
    uint32_t state;

    static constexpr uint32_t kForwarded = 1;
    static constexpr uint32_t kUnlogged = 2;
    static constexpr uint32_t kMarked = 4;

    TypeInfo* typeInfo() const { return decompress<TypeInfo>(type); }
    bool isForwarded() const { return state & kForwarded; }
    Object* forwardee() const { return decompress<Object>(type); }
    void forwardTo(Object* target) {
        type = compress(target);
        state = kForwarded;
    }

    uint32_t& elementCount() { return *reinterpret_cast<uint32_t*>(this + 1); }
    CompressedReference* field(uint32_t offset) {
        return reinterpret_cast<CompressedReference*>(reinterpret_cast<uint8_t*>(this) + offset);
    }
    size_t size() {
        auto* info = typeInfo();
        size_t bytes = info->instanceSize;
        if (info->elementSize) bytes += static_cast<size_t>(info->elementSize) * elementCount();
        return (bytes + kObjectAlignment - 1) & ~(kObjectAlignment - 1);
    }

    template <typename Visit>
    void visitReferences(Visit visit) {
        auto* info = typeInfo();
        for (uint32_t index = 0; index < info->referenceCount; ++index) visit(*field(info->referenceOffsets[index]));
        if (!info->elementsAreReferences) return;
        auto* elements = field(info->instanceSize);
        for (uint32_t index = 0; index < elementCount(); ++index) visit(elements[index]);
    }
};

static_assert(sizeof(Object) == 8);

}
