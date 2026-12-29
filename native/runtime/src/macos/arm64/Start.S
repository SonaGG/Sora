#include "Assembly.h"

function sora_run_first
    .cfi_startproc
    .cfi_undefined x30
    stp x29, x30, [sp, #-16]!
    mov x29, sp
    mov x8, x0
    mov x0, x1
    blr x8
    ldp x29, x30, [sp], #16
    ret
    .cfi_endproc
