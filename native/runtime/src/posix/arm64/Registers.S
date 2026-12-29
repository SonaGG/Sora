.macro transfer pair, base
    \pair x19, x20, [\base]
    \pair x21, x22, [\base, #16]
    \pair x23, x24, [\base, #32]
    \pair x25, x26, [\base, #48]
    \pair x27, x28, [\base, #64]
    \pair x29, x30, [\base, #80]
    \pair d8, d9, [\base, #96]
    \pair d10, d11, [\base, #112]
    \pair d12, d13, [\base, #128]
    \pair d14, d15, [\base, #144]
.endm

.section .text.sora_throw, "ax", @progbits
.globl sora_throw
.hidden sora_throw
.p2align 2
sora_throw:
    mov x1, x0
    adrp x0, sora_unwind
    add x0, x0, :lo12:sora_unwind
    b sora_capture

.section .text.sora_capture, "ax", @progbits
.globl sora_capture
.hidden sora_capture
.p2align 2
sora_capture:
    sub sp, sp, #176
    transfer stp, sp
    str x30, [sp, #160]
    mov x8, x0
    mov x0, sp
    blr x8
    transfer ldp, sp
    add sp, sp, #176
    ret

.section .text.sora_resume, "ax", @progbits
.globl sora_resume
.hidden sora_resume
.p2align 2
sora_resume:
    transfer ldp, x0
    ldr x16, [x0, #160]
    mov sp, x1
    br x16

.section .note.GNU-stack, "", @progbits
