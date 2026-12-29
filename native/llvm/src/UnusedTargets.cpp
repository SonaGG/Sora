#define SORA_WITHOUT_TARGET(name)                \
    void LLVMInitialize##name##TargetInfo() {}  \
    void LLVMInitialize##name##Target() {}  \
    void LLVMInitialize##name##TargetMC() {}  \
    void LLVMInitialize##name##AsmPrinter() {}  \
    void LLVMInitialize##name##AsmParser() {}  \
    void LLVMInitialize##name##Disassembler() {}

extern "C" {

SORA_WITHOUT_TARGET(AMDGPU)
SORA_WITHOUT_TARGET(ARM)
SORA_WITHOUT_TARGET(AVR)
SORA_WITHOUT_TARGET(BPF)
SORA_WITHOUT_TARGET(Hexagon)
SORA_WITHOUT_TARGET(Lanai)
SORA_WITHOUT_TARGET(LoongArch)
SORA_WITHOUT_TARGET(MSP430)
SORA_WITHOUT_TARGET(Mips)
SORA_WITHOUT_TARGET(NVPTX)
SORA_WITHOUT_TARGET(PowerPC)
SORA_WITHOUT_TARGET(RISCV)
SORA_WITHOUT_TARGET(SPIRV)
SORA_WITHOUT_TARGET(Sparc)
SORA_WITHOUT_TARGET(SystemZ)
SORA_WITHOUT_TARGET(VE)
SORA_WITHOUT_TARGET(WebAssembly)
SORA_WITHOUT_TARGET(XCore)

}
