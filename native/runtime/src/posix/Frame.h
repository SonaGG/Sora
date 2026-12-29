#pragma once

#include "FrameDescription.h"
#include "Registers.h"
#include "UnwindSection.h"

namespace sora {

class Frame {
public:
    explicit Frame(CapturedRegisters& captured);

    static Frame anchored(uintptr_t instructionPointer, uintptr_t anchor);

    template <typename Visit>
    static void capture(Visit visit) {
        auto run = [](CapturedRegisters* registers, void* context) {
            Frame frame(*registers);
            (*static_cast<Visit*>(context))(frame);
        };
        sora_capture(run, &visit);
    }

    uintptr_t instructionPointer() const { return instructionPointer_; }
    uintptr_t stackPointer() const { return stackPointer_; }
    uintptr_t* registerSlot(uint16_t dwarfRegister) const { return saved_[registerIndex(dwarfRegister)]; }

    bool unwind() {
        locate();
        return step();
    }

    void locate();
    bool step();
    uintptr_t landingPad(const void* personality) const;
    [[noreturn]] void resume(uintptr_t landingPad);

private:
    Frame(uintptr_t instructionPointer, uintptr_t stackPointer);

    uintptr_t callAddress() const { return instructionPointer_ - 1; }
    uintptr_t valueOf(uint64_t number) const;
    UnwindRow row() const;

    uintptr_t instructionPointer_;
    uintptr_t stackPointer_;
    UnwindSection program_;
    UnwindSection library_;
    CommonDescription common_;
    FrameDescription description_;
    UnwindEntry entry_;
    uintptr_t* saved_[kRegisterCount];
    uintptr_t values_[kRegisterCount];
};

}
