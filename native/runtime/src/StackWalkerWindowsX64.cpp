#include <windows.h>

#include "StackWalker.h"

namespace flint {

namespace {

constexpr uint16_t kStackPointer = 7;
constexpr uint32_t kMaxPairs = 512;
constexpr uint8_t kNativeRegister[] = {0, 2, 1, 3, 6, 7, 5, 4, 8, 9, 10, 11, 12, 13, 14, 15};

struct Frame {
    CONTEXT context;
    KNONVOLATILE_CONTEXT_POINTERS saved;

    uintptr_t* registerSlot(uint16_t dwarfRegister) const {
        auto* slot = saved.IntegerContext[kNativeRegister[dwarfRegister]];
        if (!slot) fail("a live reference is in an unsaved register");
        return reinterpret_cast<uintptr_t*>(slot);
    }

    uintptr_t* slot(const StackLocation& location) const {
        if (location.kind == StackLocation::kRegister) return registerSlot(location.dwarfRegister);
        auto base = location.dwarfRegister == kStackPointer ? context.Rsp : *registerSlot(location.dwarfRegister);
        return reinterpret_cast<uintptr_t*>(base + location.offset);
    }
};

bool unwind(Frame& frame) {
    DWORD64 imageBase;
    auto* function = RtlLookupFunctionEntry(frame.context.Rip, &imageBase, nullptr);
    if (!function) {
        frame.context.Rip = *reinterpret_cast<DWORD64*>(frame.context.Rsp);
        frame.context.Rsp += 8;
        return frame.context.Rip != 0;
    }
    void* handlerData;
    DWORD64 establisherFrame;
    RtlVirtualUnwind(UNW_FLAG_NHANDLER, imageBase, frame.context.Rip, function, &frame.context, &handlerData,
                     &establisherFrame, &frame.saved);
    return frame.context.Rip != 0;
}

void visitFrame(const Frame& frame, StackRecord record, RootVisitor visit, void* context) {
    uintptr_t* derived[kMaxPairs];
    uintptr_t* bases[kMaxPairs];
    intptr_t distances[kMaxPairs];
    uint32_t derivedCount = 0;
    for (uint32_t index = 0; index + 1 < record.count; index += 2) {
        auto& base = record.locations[index];
        auto& value = record.locations[index + 1];
        if (!base.holdsReference() || !value.holdsReference()) continue;
        auto* baseSlot = frame.slot(base);
        auto* valueSlot = frame.slot(value);
        if (baseSlot == valueSlot) continue;
        if (derivedCount == kMaxPairs) fail("too many derived references in one frame");
        derived[derivedCount] = valueSlot;
        bases[derivedCount] = baseSlot;
        distances[derivedCount++] = static_cast<intptr_t>(*valueSlot - *baseSlot);
    }
    for (uint32_t index = 0; index < record.count; index += 2) {
        if (record.locations[index].holdsReference()) visit(context, frame.slot(record.locations[index]));
    }
    for (uint32_t index = 0; index < derivedCount; ++index) *derived[index] = *bases[index] + distances[index];
}

}

void walkStack(const StackMapTable& table, RootVisitor visit, void* context) {
    Frame frame{};
    RtlCaptureContext(&frame.context);
    while (unwind(frame)) {
        auto record = table.find(frame.context.Rip);
        if (record.count) visitFrame(frame, record, visit, context);
    }
}

}
