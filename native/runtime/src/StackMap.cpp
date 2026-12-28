#include "StackMap.h"

#include "Object.h"

namespace sora {

namespace {

constexpr uint16_t kStackPointer = 7;

struct ObjectHeader {
    uint32_t recordCount;
    uint32_t functionCount;
    uint32_t mapSize;
};

template <typename T>
T read(const uint8_t* address) {
    T value;
    __builtin_memcpy(&value, address, sizeof(T));
    return value;
}

template <typename Visit>
const uint8_t* visitRecords(const uint8_t* object, const ObjectHeader& header, Visit visit) {
    auto* maps = object + sizeof(ObjectHeader);
    auto* cursor = maps + header.mapSize;
    for (uint32_t function = 0; function < header.functionCount; ++function) {
        auto address = reinterpret_cast<uintptr_t>(cursor) + static_cast<intptr_t>(read<int32_t>(cursor));
        StackMapReader reader(cursor + sizeof(int32_t));
        for (auto count = reader.next(); count; --count) {
            address += reader.next();
            visit(address, maps + reader.next());
        }
        cursor = reader.cursor();
    }
    return cursor;
}

const uint8_t* align4(const uint8_t* address) {
    return reinterpret_cast<const uint8_t*>((reinterpret_cast<uintptr_t>(address) + 3) & ~uintptr_t{3});
}

}

StackSlot StackMapReader::slot() {
    auto code = next();
    if (!(code & 1)) return {static_cast<int32_t>(code >> 1) * 8, kStackPointer, false};
    auto dwarfRegister = static_cast<uint16_t>(code >> 2);
    if (code & 2) return {0, dwarfRegister, true};
    return {static_cast<int32_t>(nextSigned()), dwarfRegister, false};
}

int64_t StackMapReader::nextSigned() {
    uint64_t value = 0;
    unsigned shift = 0;
    uint8_t byte;
    do {
        byte = *cursor_++;
        value |= static_cast<uint64_t>(byte & 0x7F) << shift;
        shift += 7;
    } while (byte & 0x80);
    if (shift < 64 && byte & 0x40) value |= ~uint64_t{0} << shift;
    return static_cast<int64_t>(value);
}

void StackMapTable::load(ByteRange section) {
    size_t count = 0;
    for (auto* cursor = section.begin; cursor + sizeof(ObjectHeader) <= section.end;) {
        auto header = read<ObjectHeader>(cursor);
        count += header.recordCount;
        cursor = align4(visitRecords(cursor, header, [](uintptr_t, const uint8_t*) {}));
    }
    size_t capacity = 16;
    while (capacity < count * 2) capacity *= 2;
    entries_ = static_cast<Entry*>(reserveLow(capacity * sizeof(Entry), kAddressLimit));
    if (!entries_ || !commit(entries_, capacity * sizeof(Entry))) fail("cannot allocate the stack map table");
    mask_ = capacity - 1;
    for (auto* cursor = section.begin; cursor + sizeof(ObjectHeader) <= section.end;) {
        auto header = read<ObjectHeader>(cursor);
        cursor = align4(visitRecords(cursor, header, [&](uintptr_t address, const uint8_t* map) { insert(address, map); }));
    }
}

void StackMapTable::insert(uintptr_t address, const uint8_t* map) {
    size_t slot = hash(address) & mask_;
    while (entries_[slot].address) slot = (slot + 1) & mask_;
    entries_[slot] = {static_cast<uint32_t>(address), static_cast<uint32_t>(reinterpret_cast<uintptr_t>(map))};
}

const uint8_t* StackMapTable::find(uintptr_t returnAddress) const {
    for (size_t slot = hash(returnAddress) & mask_; entries_[slot].address; slot = (slot + 1) & mask_) {
        if (entries_[slot].address == returnAddress) return reinterpret_cast<const uint8_t*>(uintptr_t{entries_[slot].map});
    }
    return nullptr;
}

}
