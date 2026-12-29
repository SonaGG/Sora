#include "StackMap.h"

#include "Object.h"

namespace sora {

namespace {

struct MapHeader {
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

const uint8_t* align4(const uint8_t* address) {
    return reinterpret_cast<const uint8_t*>((reinterpret_cast<uintptr_t>(address) + 3) & ~uintptr_t{3});
}

const uint8_t* skipNumbers(const uint8_t* cursor, uint64_t count) {
    constexpr uint64_t kContinued = 0x8080808080808080u;
    while (count >= sizeof(uint64_t)) {
        count -= ((~read<uint64_t>(cursor) & kContinued) >> 7) * 0x0101010101010101u >> 56;
        cursor += sizeof(uint64_t);
    }
    for (; count; ++cursor) count -= *cursor < 0x80;
    return cursor;
}

template <typename Visit>
void visitFunctions(ByteRange section, Visit visit) {
    for (auto* object = section.begin; object + sizeof(MapHeader) <= section.end;) {
        auto header = read<MapHeader>(object);
        auto* maps = object + sizeof(MapHeader);
        auto* cursor = maps + header.mapSize;
        for (uint32_t function = 0; function < header.functionCount; ++function) cursor = visit(cursor, maps);
        object = align4(cursor);
    }
}

uint32_t wordOf(const uint8_t* address) { return static_cast<uint32_t>(reinterpret_cast<uintptr_t>(address)); }

uint32_t addressOf(const uint8_t* function) {
    return wordOf(function) + read<uint32_t>(function);
}

}

StackSlot StackMapReader::slot() {
    auto code = next();
    if (!(code & 1)) return {static_cast<int32_t>(code >> 1) * 8, kStackPointer, false};
    auto dwarfRegister = static_cast<uint16_t>(code >> 2);
    if (code & 2) return {0, dwarfRegister, true};
    return {static_cast<int32_t>(nextSigned()), dwarfRegister, false};
}

void StackMapTable::load(ByteRange section) {
    functions_.initialize();
    visitFunctions(section, [this](const uint8_t* function, const uint8_t* maps) {
        auto* records = function + sizeof(int32_t);
        functions_.push({addressOf(function), wordOf(records), wordOf(maps)});
        StackMapReader reader(records);
        auto count = reader.next();
        return skipNumbers(reader.cursor(), count * 2);
    });
    sort();
    isLoaded_ = true;
}

void StackMapTable::sort() {
    size_t gap = 1;
    while (gap < functions_.size() / 3) gap = gap * 3 + 1;
    for (; gap; gap /= 3) {
        for (size_t index = gap; index < functions_.size(); ++index) {
            auto function = functions_[index];
            auto place = index;
            for (; place >= gap && functions_[place - gap].address > function.address; place -= gap) functions_[place] = functions_[place - gap];
            functions_[place] = function;
        }
    }
}

const uint8_t* StackMapTable::find(uintptr_t returnAddress) {
    if (returnAddress - kImageBase >= kImageLimit - kImageBase) return nullptr;
    auto address = static_cast<uint32_t>(returnAddress);
    auto& entry = cache_[hash(address)];
    if (entry.address != address) entry = {address, wordOf(decode(address))};
    return entry.map ? inImage<const uint8_t>(entry.map) : nullptr;
}

const uint8_t* StackMapTable::decode(uint32_t returnAddress) {
    size_t begin = 0;
    for (auto end = functions_.size(); begin < end;) {
        auto middle = (begin + end) / 2;
        if (functions_[middle].address <= returnAddress) begin = middle + 1;
        else end = middle;
    }
    if (!begin) return nullptr;
    auto& function = functions_[begin - 1];
    StackMapReader reader(inImage<const uint8_t>(function.records));
    auto address = function.address;
    for (auto count = reader.next(); count && address <= returnAddress; --count) {
        address += static_cast<uint32_t>(reader.next());
        auto map = reader.next();
        if (address == returnAddress) return inImage<const uint8_t>(function.maps) + map;
    }
    return nullptr;
}

}
