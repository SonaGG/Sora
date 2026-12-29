#pragma once

#include "Frame.h"
#include "Interruption.h"
#include "Thread.h"

namespace sora {

inline const Interruption* leftManagedCode(const Frame& frame, const Interruption*& next) {
    while (next && frame.stackPointer() > reinterpret_cast<uintptr_t>(next)) {
        auto* crossed = next;
        next = crossed->previous;
        if (crossed->state != Thread::kRunning) return crossed;
    }
    return nullptr;
}

template <typename Visit>
void walkFrames(const Thread& thread, Frame& frame, Visit visit) {
    auto* next = thread.interruption;
    while (frame.unwind()) {
        auto* crossed = leftManagedCode(frame, next);
        if (!crossed) {
            if (!visit(frame)) return;
            continue;
        }
        if (crossed->state == Thread::kDetached || !crossed->anchorStack) return;
        frame = crossed->frame ? *crossed->frame : Frame::anchored(crossed->anchorAddress, crossed->anchorStack);
    }
}

}
