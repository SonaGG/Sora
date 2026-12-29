.text

.globl sora_test_run
.p2align 2
sora_test_run:
    .cfi_startproc
    stp x29, x30, [sp, #-160]!
    .cfi_def_cfa_offset 160
    .cfi_offset x29, -160
    .cfi_offset x30, -152
    stp x19, x20, [sp, #16]
    .cfi_offset x19, -144
    .cfi_offset x20, -136
    stp x21, x22, [sp, #32]
    .cfi_offset x21, -128
    .cfi_offset x22, -120
    stp x23, x24, [sp, #48]
    .cfi_offset x23, -112
    .cfi_offset x24, -104
    stp x25, x26, [sp, #64]
    .cfi_offset x25, -96
    .cfi_offset x26, -88
    stp x27, x28, [sp, #80]
    .cfi_offset x27, -80
    .cfi_offset x28, -72
    stp d8, d9, [sp, #96]
    .cfi_offset b8, -64
    .cfi_offset b9, -56
    stp d10, d11, [sp, #112]
    .cfi_offset b10, -48
    .cfi_offset b11, -40
    stp d12, d13, [sp, #128]
    .cfi_offset b12, -32
    .cfi_offset b13, -24
    stp d14, d15, [sp, #144]
    .cfi_offset b14, -16
    .cfi_offset b15, -8
    adrp x8, sora_test_stack
    mov x9, sp
    str x9, [x8, :lo12:sora_test_stack]
    mov x8, x0
    mov x0, x1
    blr x8
sora_test_leave:
    ldp x19, x20, [sp, #16]
    ldp x21, x22, [sp, #32]
    ldp x23, x24, [sp, #48]
    ldp x25, x26, [sp, #64]
    ldp x27, x28, [sp, #80]
    ldp d8, d9, [sp, #96]
    ldp d10, d11, [sp, #112]
    ldp d12, d13, [sp, #128]
    ldp d14, d15, [sp, #144]
    ldp x29, x30, [sp], #160
    ret
    .cfi_endproc

.globl sora_test_abandon
.p2align 2
sora_test_abandon:
    adrp x8, sora_test_stack
    ldr x9, [x8, :lo12:sora_test_stack]
    mov sp, x9
    b sora_test_leave

.bss
.p2align 3
sora_test_stack:
    .quad 0

.section .note.GNU-stack, "", @progbits
