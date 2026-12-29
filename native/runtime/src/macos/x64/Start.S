.intel_syntax noprefix
#include "Assembly.h"

function sora_run_first
    .cfi_startproc
    .cfi_undefined rip
    push rbp
    mov rbp, rsp
    mov rax, rdi
    mov rdi, rsi
    call rax
    pop rbp
    ret
    .cfi_endproc
