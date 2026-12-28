#include "StackMap.h"

#include "Object.h"

namespace flint {

namespace {

constexpr uint32_t kStatepointConstants = 3;
constexpr size_t kRecordHeaderSize = 16;

struct SectionHeader {
    uint8_t version;
    uint8_t reserved0;
    uint16_t reserved1;
    uint32_t functionCount;
    uint32_t constantCount;
    uint32_t recordCount;
};

struct FunctionEntry {
    uint64_t address;
    uint64_t stackSize;
    uint64_t recordCount;
};

template <typename T>
T read(const uint8_t* address) {
    T value;
    __builtin_memcpy(&value, address, sizeof(T));
    return value;
}

const uint8_t* align8(const uint8_t* address) {
    return reinterpret_cast<const uint8_t*>((reinterpret_cast<uintptr_t>(address) + 7) & ~uintptr_t{7});
}

const uint8_t* nextRecord(const uint8_t* record) {
    auto locationCount = read<uint16_t>(record + 14);
    auto* tail = align8(record + kRecordHeaderSize + locationCount * sizeof(StackLocation));
    auto liveOutCount = read<uint16_t>(tail + 2);
    return align8(tail + 4 + liveOutCount * 4u);
}

}

template <typename Visit>
void StackMapTable::visitRecords(ByteRange section, Visit visit) {
    auto* cursor = align8(section.begin);
    while (cursor + sizeof(SectionHeader) <= section.end) {
        auto header = read<SectionHeader>(cursor);
        if (header.version != 3) return;
        auto* functions = cursor + sizeof(SectionHeader);
        auto* record = functions + header.functionCount * sizeof(FunctionEntry) + header.constantCount * sizeof(uint64_t);
        for (uint32_t index = 0; index < header.functionCount; ++index) {
            auto function = read<FunctionEntry>(functions + index * sizeof(FunctionEntry));
            for (uint64_t item = 0; item < function.recordCount; ++item) {
                visit(static_cast<uintptr_t>(function.address) + read<uint32_t>(record + 8), record);
                record = nextRecord(record);
            }
        }
        cursor = record;
    }
}

void StackMapTable::load(ByteRange section) {
    if (!section.begin) return;
    size_t count = 0;
    visitRecords(section, [&](uintptr_t, const uint8_t*) { ++count; });
    size_t capacity = 16;
    while (capacity < count * 2) capacity *= 2;
    entries_ = static_cast<Entry*>(reserveLow(capacity * sizeof(Entry), kAddressLimit));
    if (!entries_ || !commit(entries_, capacity * sizeof(Entry))) fail("cannot allocate the stack map table");
    mask_ = capacity - 1;
    visitRecords(section, [&](uintptr_t address, const uint8_t* record) { insert(address, record); });
}

void StackMapTable::insert(uintptr_t address, const uint8_t* record) {
    size_t slot = hash(address) & mask_;
    while (entries_[slot].address) slot = (slot + 1) & mask_;
    entries_[slot] = {address, record};
}

StackRecord StackMapTable::find(uintptr_t returnAddress) const {
    if (!entries_) return {nullptr, 0};
    for (size_t slot = hash(returnAddress) & mask_; entries_[slot].address; slot = (slot + 1) & mask_) {
        if (entries_[slot].address != returnAddress) continue;
        auto* record = entries_[slot].record;
        auto* locations = reinterpret_cast<const StackLocation*>(record + kRecordHeaderSize);
        auto skipped = kStatepointConstants + static_cast<uint32_t>(locations[2].offset);
        return {locations + skipped, read<uint16_t>(record + 14) - skipped};
    }
    return {nullptr, 0};
}

}
