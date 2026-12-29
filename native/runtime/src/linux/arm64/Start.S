.section .text.sora_entry, "ax", @progbits
.globl sora_entry
.hidden sora_entry
.p2align 2
sora_entry:
    .cfi_startproc
    .cfi_undefined x30
    mov x29, xzr
    mov x30, xzr
    mov x5, x0
    ldr x1, [sp]
    add x2, sp, #8
    mov x6, sp
    adrp x0, run
    add x0, x0, :lo12:run
    adrp x3, skip
    add x3, x3, :lo12:skip
    mov x4, xzr
    bl __libc_start_main
    brk #1
    .cfi_endproc

.p2align 2
run:
    .cfi_startproc
    .cfi_undefined x30
    stp x29, x30, [sp, #-16]!
    bl sora_enter
    brk #1
    .cfi_endproc

.p2align 2
skip:
    ret

.section .note.GNU-stack, "", @progbits
