#pragma once

.macro function name
    .section .text.\name, "ax", @progbits
    .globl \name
    .hidden \name
#ifdef __aarch64__
    .p2align 2
#endif
\name:
.endm

#ifdef __aarch64__
.macro address register, name
    adrp \register, \name
    add \register, \register, :lo12:\name
.endm

.macro jump name
    b \name
.endm
#else
.macro address register, name
    lea \register, [rip + \name]
.endm

.macro jump name
    jmp \name
.endm
#endif

.macro storage name
    .local \name
    .comm \name, 8, 8
.endm

.section .note.GNU-stack, "", @progbits
