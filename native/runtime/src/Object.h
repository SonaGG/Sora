#pragma once

#include <cstddef>
#include <cstdint>

#include "ObjectHeader.h"

namespace sora {

constexpr unsigned kReferenceShift = 3;
constexpr uintptr_t kAddressLimit = kReferenceBase + (uintptr_t{1} << (32 + kReferenceShift));
constexpr size_t kObjectAlignment = 8;

struct TypeInfo {
    uint32_t id;
    uint32_t instanceSize;
    uint8_t elementSize;
    uint8_t traits;
    uint16_t nameFlags;
    uint32_t referenceCount;
    uint32_t methodCount;
    uint32_t name;
    uint32_t table[];

    static constexpr uint8_t kElementsAreReferences = 1;
    static constexpr uint8_t kWeak = 2;
    static constexpr uint8_t kForeign = 8;
    static constexpr uint8_t kForeignSubclass = 16;
    static constexpr uint8_t kElementsHoldReferences = 32;
    static constexpr uint16_t kPackageLength = 0x3FFF;
    static constexpr uint16_t kShowsPackage = 0x4000;
    static constexpr uint16_t kShowsName = 0x8000;

    bool elementsAreReferences() const { return traits & kElementsAreReferences; }
    bool elementsHoldReferences() const { return traits & kElementsHoldReferences; }
    bool hasElementReferences() const { return traits & (kElementsAreReferences | kElementsHoldReferences); }
    bool isWeak() const { return traits & kWeak; }
    bool isForeign() const { return traits & kForeign; }
    bool isForeignSubclass() const { return traits & kForeignSubclass; }
    const uint32_t* referenceOffsets() const { return table + methodCount; }
    const uint32_t* instanceRanges() const { return referenceOffsets() + referenceCount + elementsHoldReferences(); }
    uint32_t elementMask() const { return elementsAreReferences() ? 1 : referenceOffsets()[referenceCount]; }
    size_t elementSlots() const { return elementSize / sizeof(uint32_t); }
};

using CompressedReference = uint32_t;

template <typename T>
T* decompress(CompressedReference reference) {
    auto address = static_cast<uintptr_t>(reference) << kReferenceShift;
    if constexpr (kReferenceBase != 0) address = reference ? kReferenceBase | address : 0;
    return reinterpret_cast<T*>(address);
}

inline CompressedReference compress(const void* address) {
    return static_cast<CompressedReference>(reinterpret_cast<uintptr_t>(address) >> kReferenceShift);
}

struct Object {
    uint32_t type;
    uint32_t state;

    static constexpr uint32_t kForwarded = 1;
    static constexpr uint32_t kUnlogged = 2;
    static constexpr uint32_t kMarked = 4;
    static constexpr uint32_t kPinned = 8;
    static constexpr uint32_t kHashShift = 4;

    TypeInfo* typeInfo() const { return inImage<TypeInfo>(type); }
    void setTypeInfo(const TypeInfo* info) { type = static_cast<uint32_t>(reinterpret_cast<uintptr_t>(info)); }
    bool isForwarded() const { return state & kForwarded; }
    Object* forwardee() const { return decompress<Object>(type); }

    ObjectHeader header() const {
        ObjectHeader header;
        __atomic_load(words(), &header, __ATOMIC_ACQUIRE);
        return header;
    }
    void setHeader(ObjectHeader header) { __atomic_store(words(), &header, __ATOMIC_RELAXED); }
    bool replaceHeader(ObjectHeader& expected, ObjectHeader header) {
        return __atomic_compare_exchange(words(), &expected, &header, false, __ATOMIC_ACQ_REL, __ATOMIC_ACQUIRE);
    }

    uint32_t setBits(uint32_t bits) { return __atomic_fetch_or(&state, bits, __ATOMIC_ACQ_REL); }
    uint32_t clearBits(uint32_t bits) { return __atomic_fetch_and(&state, ~bits, __ATOMIC_ACQ_REL); }

    uint32_t& elementCount() { return *reinterpret_cast<uint32_t*>(this + 1); }
    CompressedReference* field(uint32_t offset) {
        return reinterpret_cast<CompressedReference*>(reinterpret_cast<uint8_t*>(this) + offset);
    }
    CompressedReference* elementReferences() { return field(typeInfo()->instanceSize); }
    CompressedReference* elementsEnd() { return elementReferences() + typeInfo()->elementSlots() * elementCount(); }
    size_t size() { return size(typeInfo()); }
    size_t size(const TypeInfo* info) {
        size_t bytes = info->instanceSize;
        if (info->elementSize) bytes += static_cast<size_t>(info->elementSize) * elementCount();
        return (bytes + kObjectAlignment - 1) & ~(kObjectAlignment - 1);
    }

    template <typename Visit>
    void visitReferences(Visit visit) {
        auto* info = typeInfo();
        for (uint32_t index = 0; index < info->referenceCount; ++index) visit(*field(info->referenceOffsets()[index]));
        if (info->hasElementReferences()) visitElements(elementReferences(), elementsEnd(), visit);
    }

    template <typename Slot, typename Visit>
    void visitElements(Slot* begin, Slot* end, Visit visit) {
        auto* info = typeInfo();
        if (info->elementsAreReferences()) {
            for (auto* slot = begin; slot < end; ++slot) visit(*slot);
            return;
        }
        size_t slots = info->elementSlots();
        uint32_t mask = info->elementMask();
        size_t position = static_cast<size_t>(begin - elementReferences()) % slots;
        for (auto* slot = begin; slot < end; ++slot) {
            if (mask >> position & 1) visit(*slot);
            if (++position == slots) position = 0;
        }
    }

private:
    ObjectHeader* words() const { return reinterpret_cast<ObjectHeader*>(const_cast<Object*>(this)); }
};

inline ObjectHeader ObjectHeader::forwarding(const Object* target) { return {compress(target), Object::kForwarded}; }
inline bool ObjectHeader::isForwarded() const { return state & Object::kForwarded; }
inline Object* ObjectHeader::forwardee() const { return decompress<Object>(type); }

static_assert(sizeof(Object) == 8);

}
