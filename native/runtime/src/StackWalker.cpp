#include "StackWalker.h"

#include "FrameWalk.h"

namespace sora {

namespace {

constexpr uint32_t kMaxReferences = 512;

uintptr_t* locate(const Frame& frame, const StackSlot& location) {
    if (location.isRegister) return frame.registerSlot(location.dwarfRegister);
    auto base = location.dwarfRegister == kStackPointer ? frame.stackPointer() : *frame.registerSlot(location.dwarfRegister);
    return reinterpret_cast<uintptr_t*>(base + static_cast<intptr_t>(location.offset));
}

void visitFrame(const Frame& frame, const uint8_t* map, RootVisitor visit, void* context) {
    StackMapReader reader(map);
    auto header = reader.next();
    auto baseCount = static_cast<uint32_t>(header >> 1);
    if (!(header & 1)) {
        while (baseCount--) visit(context, locate(frame, reader.slot()));
        return;
    }
    uintptr_t* bases[kMaxReferences];
    uintptr_t* derived[kMaxReferences];
    uint32_t origins[kMaxReferences];
    if (baseCount > kMaxReferences) fail("too many references in one frame");
    for (uint32_t index = 0; index < baseCount; ++index) bases[index] = locate(frame, reader.slot());
    auto derivedCount = static_cast<uint32_t>(reader.next());
    if (derivedCount > kMaxReferences) fail("too many derived references in one frame");
    for (uint32_t index = 0; index < derivedCount; ++index) {
        derived[index] = locate(frame, reader.slot());
        origins[index] = static_cast<uint32_t>(reader.next());
        *derived[index] -= *bases[origins[index]];
    }
    for (uint32_t index = 0; index < baseCount; ++index) visit(context, bases[index]);
    for (uint32_t index = 0; index < derivedCount; ++index) *derived[index] += *bases[origins[index]];
}

}

void walkStack(StackMapTable& table, const Thread& thread, RootVisitor visit, void* context) {
    auto walk = [&](Frame& frame) {
        walkFrames(thread, frame, [&](const Frame& current) {
            if (auto* map = table.find(current.instructionPointer())) visitFrame(current, map, visit, context);
            return true;
        });
    };
    if (&thread == &sora_thread) {
        Frame::capture(walk);
    } else if (thread.frame) {
        Frame frame = *thread.frame;
        walk(frame);
    } else if (thread.anchorStack) {
        Frame frame = Frame::anchored(thread.anchorAddress, thread.anchorStack);
        walk(frame);
    }
}

}
