#pragma once

#include <cstddef>
#include <cstdint>

namespace sora {

constexpr size_t kRegisterCount = 17;
constexpr uint64_t kReturnRegister = 16;

constexpr uint64_t registerIndex(uint64_t dwarfRegister) { return dwarfRegister; }

constexpr uintptr_t withoutSignature(uintptr_t returnAddress) { return returnAddress; }

struct CapturedRegisters {
    static constexpr uint8_t kNumbers[] = {15, 14, 13, 12, 6, 3};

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
