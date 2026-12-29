#pragma once

.macro function name
    .text
    .globl _\name
    .private_extern _\name
#ifdef __aarch64__
    .p2align 2
#endif
_\name:
.endm

#ifdef __aarch64__
.macro address register, name
    adrp \register, _\name@PAGE
    add \register, \register, _\name@PAGEOFF
.endm

.macro jump name
    b _\name
.endm
#else
.macro address register, name
    lea \register, [rip + _\name]
.endm

.macro jump name
    jmp _\name
.endm
#endif

.macro storage name
    .zerofill __DATA, __bss, _\name, 8, 3
.endm
