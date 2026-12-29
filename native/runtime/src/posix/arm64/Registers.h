#pragma once

#include <cstddef>
#include <cstdint>

namespace sora {

constexpr size_t kRegisterCount = 20;
constexpr uint64_t kFramePointer = 29;
constexpr uint64_t kReturnRegister = 30;

constexpr uint64_t registerIndex(uint64_t dwarfRegister) {
    if (dwarfRegister >= 19 && dwarfRegister <= 30) return dwarfRegister - 19;
    if (dwarfRegister >= 72 && dwarfRegister <= 79) return dwarfRegister - 60;
    return kRegisterCount;
}

inline uintptr_t withoutSignature(uintptr_t returnAddress) {
    register uintptr_t link __asm__("x30") = returnAddress;
    __asm__("hint #7" : "+r"(link));
    return link;
}

struct alignas(16) CapturedRegisters {
    static constexpr uint8_t kNumbers[] = {19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 72, 73, 74, 75, 76, 77, 78, 79};

    uintptr_t values[sizeof(kNumbers)];
    uintptr_t returnAddress;

    uintptr_t stackPointer() const { return reinterpret_cast<uintptr_t>(this + 1); }
};

}

extern "C" {

using CapturedVisitor = void (*)(sora::CapturedRegisters* registers, void* context);

void sora_capture(CapturedVisitor visitor, void* context);
[[noreturn]] void sora_resume(const sora::CapturedRegisters* registers, uintptr_t stackPointer);

}
