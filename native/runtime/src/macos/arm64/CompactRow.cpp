#include "Platform.h"
#include "StackMap.h"
#include "UnwindEntry.h"

namespace sora {

namespace {

constexpr uint32_t kModeMask = 0x0F000000;
constexpr uint32_t kFrameless = 0x02000000;
constexpr uint32_t kFramed = 0x04000000;
constexpr uint32_t kGeneralPairs = 5;
constexpr uint32_t kPairs = 9;
constexpr uint64_t kFirstGeneral = 19;
constexpr uint64_t kFirstVector = 72;

}

UnwindRow UnwindEntry::compactRow() const {
    UnwindRow row;
    row.frameExpression = nullptr;
    row.argumentsSize = 0;
    row.changed = 0;
    intptr_t position = 0;
    if ((encoding & kModeMask) == kFramed) {
        row.frameRegister = kFramePointer;
        row.frameOffset = 16;
        row.set(registerIndex(kFramePointer), {UnwindRow::kSaved, -16});
        row.set(registerIndex(kReturnRegister), {UnwindRow::kSaved, -8});
        position = -16;
    } else if ((encoding & kModeMask) == kFrameless) {
        row.frameRegister = kStackPointer;
        row.frameOffset = static_cast<intptr_t>(encoding >> 12 & 0xFFF) * 16;
    } else {
        fail("unknown compact unwind data");
    }
    for (uint32_t pair = 0; pair < kPairs; ++pair) {
        if (!(encoding >> pair & 1)) continue;
        auto first = pair < kGeneralPairs ? kFirstGeneral + pair * 2 : kFirstVector + (pair - kGeneralPairs) * 2;
        row.set(registerIndex(first), {UnwindRow::kSaved, position -= 8});
        row.set(registerIndex(first + 1), {UnwindRow::kSaved, position -= 8});
    }
    return row;
}

}
