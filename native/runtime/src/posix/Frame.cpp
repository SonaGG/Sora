#include "Frame.h"

#include "CallSiteTable.h"
#include "Expression.h"
#include "Platform.h"
#include "StackMap.h"
#include "UnwindRow.h"

namespace sora {

Frame::Frame(uintptr_t instructionPointer, uintptr_t stackPointer)
    : instructionPointer_(instructionPointer), stackPointer_(stackPointer), program_(UnwindSection::ofProgram()), library_{}, saved_{} {
    common_.address = nullptr;
}

Frame::Frame(CapturedRegisters& captured) : Frame(captured.returnAddress, captured.stackPointer()) {
    for (size_t index = 0; index < sizeof(CapturedRegisters::kNumbers); ++index) {
        saved_[registerIndex(CapturedRegisters::kNumbers[index])] = &captured.values[index];
    }
}

Frame Frame::anchored(uintptr_t instructionPointer, uintptr_t anchor) {
#ifdef __aarch64__
    auto* registers = reinterpret_cast<uintptr_t*>(anchor);
    Frame frame(instructionPointer, registers[1]);
    frame.saved_[registerIndex(kFramePointer)] = registers;
    return frame;
#else
    return Frame(instructionPointer, anchor);
#endif
}

void Frame::locate() {
    auto address = callAddress();
    const UnwindSection* section = &program_;
    if (!program_.contains(address)) {
        if (!library_.contains(address)) library_ = UnwindSection::ofLibrary(address);
        section = &library_;
    }
    entry_ = section->find(address);
    if (entry_.isCompact()) {
        if (!entry_.encoding) fail("a frame has no unwind data");
        description_.table = 0;
        common_.returnRegister = kReturnRegister;
        return;
    }
    if (!entry_.description || !description_.read(entry_.description, address, common_)) fail("a frame has no unwind data");
}

uintptr_t Frame::valueOf(uint64_t number) const {
    if (number == kStackPointer) return stackPointer_;
    auto index = registerIndex(number);
    if (index >= kRegisterCount || !saved_[index]) fail("unwind data uses an unsaved register");
    return *saved_[index];
}

UnwindRow Frame::row() const { return entry_.isCompact() ? entry_.compactRow() : UnwindRow::at(common_, description_, callAddress()); }

bool Frame::step() {
    auto row = this->row();
    auto registers = [this](uint64_t number) { return valueOf(number); };
    auto frame = row.frameExpression ? evaluate(row.frameExpression, registers) : valueOf(row.frameRegister) + static_cast<uintptr_t>(row.frameOffset);
    auto returnIndex = registerIndex(common_.returnRegister);
    if (row.changed >> returnIndex & 1 && row.rules[returnIndex].kind == UnwindRow::kUndefined) return false;
    uintptr_t* saved[kRegisterCount];
    __builtin_memcpy(saved, saved_, sizeof(saved));
    for (auto changed = row.changed; changed; changed &= changed - 1) {
        auto index = static_cast<size_t>(__builtin_ctz(changed));
        auto [kind, value] = row.rules[index];
        auto* expression = reinterpret_cast<const uint8_t*>(value);
        switch (kind) {
            case UnwindRow::kUnchanged: break;
            case UnwindRow::kUndefined: saved[index] = nullptr; break;
            case UnwindRow::kSaved: saved[index] = reinterpret_cast<uintptr_t*>(frame + static_cast<uintptr_t>(value)); break;
            case UnwindRow::kSavedAt: saved[index] = reinterpret_cast<uintptr_t*>(evaluate(expression, registers, frame)); break;
            case UnwindRow::kRegister: saved[index] = saved_[registerIndex(static_cast<uint64_t>(value))]; break;
            case UnwindRow::kValue: values_[index] = frame + static_cast<uintptr_t>(value); saved[index] = &values_[index]; break;
            case UnwindRow::kValueAt: values_[index] = evaluate(expression, registers, frame); saved[index] = &values_[index]; break;
        }
    }
    __builtin_memcpy(saved_, saved, sizeof(saved_));
    instructionPointer_ = withoutSignature(*saved_[returnIndex]);
    stackPointer_ = frame;
    return instructionPointer_ != 0;
}

uintptr_t Frame::landingPad(const void* personality) const {
    if (!description_.table || common_.personality != reinterpret_cast<uintptr_t>(personality)) return 0;
    return findLandingPad(reinterpret_cast<const uint8_t*>(description_.table), description_.function, instructionPointer_);
}

void Frame::resume(uintptr_t landingPad) {
    CapturedRegisters registers;
    for (size_t index = 0; index < sizeof(CapturedRegisters::kNumbers); ++index) {
        registers.values[index] = *saved_[registerIndex(CapturedRegisters::kNumbers[index])];
    }
    registers.returnAddress = landingPad;
    sora_resume(&registers, stackPointer_ + row().argumentsSize);
}

}
