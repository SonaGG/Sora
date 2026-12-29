#include "Platform.h"
#include "StackMap.h"
#include "UnwindEntry.h"

namespace sora {

namespace {

constexpr uint32_t kModeMask = 0x0F000000;
constexpr uint32_t kFramed = 0x01000000;
constexpr uint32_t kFrameless = 0x02000000;
constexpr uint32_t kLargeFrameless = 0x03000000;
constexpr uint32_t kSlots = 5;
constexpr uint32_t kSavedRegisters = 6;
constexpr uint32_t kOrders = 120;
constexpr intptr_t kWord = 8;
constexpr uint8_t kDwarfNumbers[] = {3, 12, 13, 14, 15, 6};
constexpr uint64_t kFramePointer = 6;

uint32_t field(uint32_t encoding, uint32_t position, uint32_t width) { return encoding >> position & ((1u << width) - 1); }

void save(UnwindRow& row, uint32_t number, intptr_t position) {
    row.set(registerIndex(kDwarfNumbers[number]), {UnwindRow::kSaved, position});
}

void readFramed(UnwindRow& row, uint32_t encoding) {
    row.frameRegister = kFramePointer;
    row.frameOffset = 2 * kWord;
    row.set(registerIndex(kFramePointer), {UnwindRow::kSaved, -2 * kWord});
    auto position = -(static_cast<intptr_t>(field(encoding, 16, 8)) + 2) * kWord;
    for (uint32_t slot = 0; slot < kSlots; ++slot, position += kWord) {
        if (auto number = field(encoding, slot * 3, 3)) save(row, number - 1, position);
    }
}

uint32_t takeUnused(uint32_t& unused, uint32_t position) {
    auto remaining = unused;
    while (position--) remaining &= remaining - 1;
    auto number = static_cast<uint32_t>(__builtin_ctz(remaining));
    unused &= ~(1u << number);
    return number;
}

void readFrameless(UnwindRow& row, uint32_t encoding, uintptr_t function) {
    auto size = field(encoding, 16, 8);
    row.frameRegister = kStackPointer;
    if ((encoding & kModeMask) == kFrameless) {
        row.frameOffset = size * kWord;
    } else {
        uint32_t reserved;
        __builtin_memcpy(&reserved, reinterpret_cast<const void*>(function + size), sizeof(reserved));
        row.frameOffset = reserved + field(encoding, 13, 3) * kWord;
    }
    auto count = field(encoding, 10, 3);
    auto order = field(encoding, 0, 10);
    auto unused = (1u << kSavedRegisters) - 1;
    auto orders = kOrders;
    for (auto left = kSavedRegisters - count; left > 1; --left) orders /= left;
    auto position = -(static_cast<intptr_t>(count) + 1) * kWord;
    for (uint32_t index = 0; index < count; ++index, position += kWord) {
        save(row, takeUnused(unused, order / orders), position);
        order %= orders;
        if (index + 1 < kSlots) orders /= kSlots - index;
    }
}

}

UnwindRow UnwindEntry::compactRow() const {
    UnwindRow row;
    row.frameExpression = nullptr;
    row.argumentsSize = 0;
    row.changed = 0;
    row.set(registerIndex(kReturnRegister), {UnwindRow::kSaved, -kWord});
    auto mode = encoding & kModeMask;
    if (mode == kFramed) readFramed(row, encoding);
    else if (mode == kFrameless || mode == kLargeFrameless) readFrameless(row, encoding, function);
    else fail("unknown compact unwind data");
    return row;
}

}
