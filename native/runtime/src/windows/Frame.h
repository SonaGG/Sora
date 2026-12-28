#pragma once

#include <windows.h>

#include "Platform.h"

namespace sora {

class Frame {
public:
    template <typename Visit>
    static void capture(Visit visit) {
        Frame frame{};
        RtlCaptureContext(&frame.context_);
        visit(frame);
    }

    uintptr_t instructionPointer() const { return context_.Rip; }
    uintptr_t stackPointer() const { return context_.Rsp; }

    uintptr_t* registerSlot(uint16_t dwarfRegister) const {
        auto* slot = saved_.IntegerContext[kNativeRegister[dwarfRegister]];
        if (!slot) fail("a live reference is in an unsaved register");
        return reinterpret_cast<uintptr_t*>(slot);
    }

    bool unwind() {
        DWORD64 imageBase;
        auto* function = RtlLookupFunctionEntry(context_.Rip, &imageBase, nullptr);
        if (!function) {
            context_.Rip = *reinterpret_cast<DWORD64*>(context_.Rsp);
            context_.Rsp += 8;
            return context_.Rip != 0;
        }
        void* handlerData;
        DWORD64 establisherFrame;
        RtlVirtualUnwind(UNW_FLAG_NHANDLER, imageBase, context_.Rip, function, &context_, &handlerData, &establisherFrame, &saved_);
        return context_.Rip != 0;
    }

private:
    static constexpr uint8_t kNativeRegister[] = {0, 2, 1, 3, 6, 7, 5, 4, 8, 9, 10, 11, 12, 13, 14, 15};

    CONTEXT context_;
    KNONVOLATILE_CONTEXT_POINTERS saved_;
};

}
