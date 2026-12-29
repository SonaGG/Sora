#pragma once

.macro function name
    .section .text.\name, "ax", @progbits
    .globl \name
    .hidden \name
    .p2align 2
\name:
.endm

.macro address register, name
    adrp \register, \name
    add \register, \register, :lo12:\name
.endm

.macro jump name
    b \name
.endm

.macro storage name
    .local \name
    .comm \name, 8, 8
.endm

.section .note.GNU-stack, "", @progbits
