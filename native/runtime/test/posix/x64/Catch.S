.intel_syntax noprefix
.text

.globl sora_test_run
.p2align 4
sora_test_run:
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
    mov [rip + sora_test_stack], rsp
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

.globl sora_test_abandon
.p2align 4
sora_test_abandon:
    mov rsp, [rip + sora_test_stack]
    jmp sora_test_leave

.bss
.p2align 3
sora_test_stack:
    .quad 0

.section .note.GNU-stack, "", @progbits
