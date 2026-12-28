#include <windows.h>

#include "StackWalker.h"

namespace sora {

namespace {

constexpr uint16_t kStackPointer = 7;
constexpr uint32_t kMaxReferences = 512;
constexpr uint8_t kNativeRegister[] = {0, 2, 1, 3, 6, 7, 5, 4, 8, 9, 10, 11, 12, 13, 14, 15};

struct Frame {
    CONTEXT context;
    KNONVOLATILE_CONTEXT_POINTERS saved;

    uintptr_t* registerSlot(uint16_t dwarfRegister) const {
        auto* slot = saved.IntegerContext[kNativeRegister[dwarfRegister]];
        if (!slot) fail("a live reference is in an unsaved register");
        return reinterpret_cast<uintptr_t*>(slot);
    }

    uintptr_t* slot(const StackSlot& location) const {
        if (location.isRegister) return registerSlot(location.dwarfRegister);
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

void visitFrame(const Frame& frame, const uint8_t* map, RootVisitor visit, void* context) {
    StackMapReader reader(map);
    auto header = reader.next();
    auto baseCount = static_cast<uint32_t>(header >> 1);
    if (!(header & 1)) {
        while (baseCount--) visit(context, frame.slot(reader.slot()));
        return;
    }
    uintptr_t* bases[kMaxReferences];
    uintptr_t* derived[kMaxReferences];
    uint32_t origins[kMaxReferences];
    if (baseCount > kMaxReferences) fail("too many references in one frame");
    for (uint32_t index = 0; index < baseCount; ++index) bases[index] = frame.slot(reader.slot());
    auto derivedCount = static_cast<uint32_t>(reader.next());
    if (derivedCount > kMaxReferences) fail("too many derived references in one frame");
    for (uint32_t index = 0; index < derivedCount; ++index) {
        derived[index] = frame.slot(reader.slot());
        origins[index] = static_cast<uint32_t>(reader.next());
        *derived[index] -= *bases[origins[index]];
    }
    for (uint32_t index = 0; index < baseCount; ++index) visit(context, bases[index]);
    for (uint32_t index = 0; index < derivedCount; ++index) *derived[index] += *bases[origins[index]];
}

}

void walkStack(const StackMapTable& table, RootVisitor visit, void* context) {
    Frame frame{};
    RtlCaptureContext(&frame.context);
    while (unwind(frame)) {
        if (auto* map = table.find(frame.context.Rip)) visitFrame(frame, map, visit, context);
    }
}

}
