.intel_syntax noprefix
#include "Assembly.h"

function sora_test_run
    .cfi_startproc
    push rbx
    .cfi_def_cfa_offset 16
    .cfi_offset rbx, -16
    push rbp
    .cfi_def_cfa_offset 24
    .cfi_offset rbp, -24
    push r12
    .cfi_def_cfa_offset 32
    .cfi_offset r12, -32
    push r13
    .cfi_def_cfa_offset 40
    .cfi_offset r13, -40
    push r14
    .cfi_def_cfa_offset 48
    .cfi_offset r14, -48
    push r15
    .cfi_def_cfa_offset 56
    .cfi_offset r15, -56
    sub rsp, 8
    .cfi_def_cfa_offset 64
    address rax, sora_test_stack
    mov [rax], rsp
    mov rax, rdi
    mov rdi, rsi
    call rax
sora_test_leave:
    add rsp, 8
    pop r15
    pop r14
    pop r13
    pop r12
    pop rbp
    pop rbx
    ret
    .cfi_endproc

function sora_test_abandon
    address rax, sora_test_stack
    mov rsp, [rax]
    jmp sora_test_leave

storage sora_test_stack
