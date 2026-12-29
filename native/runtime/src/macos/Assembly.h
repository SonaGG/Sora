#pragma once

.macro function name
    .text
    .globl _\name
    .private_extern _\name
    .p2align 2
_\name:
.endm

.macro address register, name
    adrp \register, _\name@PAGE
    add \register, \register, _\name@PAGEOFF
.endm

.macro storage name
    .zerofill __DATA, __bss, _\name, 8, 3
.endm

.macro jump name
    b _\name
.endm
