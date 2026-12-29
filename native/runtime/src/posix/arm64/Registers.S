#include "Assembly.h"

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

function sora_throw
    mov x1, x0
    address x0, sora_unwind
    jump sora_capture

.macro saved first, second, offset
    .cfi_offset \first, \offset - 176
    .cfi_offset \second, \offset - 168
.endm

function sora_capture
    .cfi_startproc
    sub sp, sp, #176
    .cfi_def_cfa_offset 176
    transfer stp, sp
    saved x19, x20, 0
    saved x21, x22, 16
    saved x23, x24, 32
    saved x25, x26, 48
    saved x27, x28, 64
    saved x29, x30, 80
    saved d8, d9, 96
    saved d10, d11, 112
    saved d12, d13, 128
    saved d14, d15, 144
    str x30, [sp, #160]
    mov x8, x0
    mov x0, sp
    blr x8
    transfer ldp, sp
    add sp, sp, #176
    ret
    .cfi_endproc

function sora_resume
    transfer ldp, x0
    ldr x16, [x0, #160]
    mov sp, x1
    br x16
