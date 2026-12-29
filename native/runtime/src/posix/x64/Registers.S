.intel_syntax noprefix
.text

.section .text.sora_throw, "ax", @progbits
.globl sora_throw
.hidden sora_throw
sora_throw:
    mov rsi, rdi
    lea rdi, [rip + sora_unwind]
    jmp sora_capture

.section .text.sora_capture, "ax", @progbits
.globl sora_capture
.hidden sora_capture
sora_capture:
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
    mov rax, rdi
    mov rdi, rsp
    sub rsp, 8
    .cfi_def_cfa_offset 64
    call rax
    add rsp, 8
    pop r15
    pop r14
    pop r13
    pop r12
    pop rbp
    pop rbx
    ret
    .cfi_endproc

.section .text.sora_resume, "ax", @progbits
.globl sora_resume
.hidden sora_resume
sora_resume:
    mov r15, [rdi]
    mov r14, [rdi + 8]
    mov r13, [rdi + 16]
    mov r12, [rdi + 24]
    mov rbp, [rdi + 32]
    mov rbx, [rdi + 40]
    mov rax, [rdi + 48]
    mov rsp, rsi
    jmp rax

.section .note.GNU-stack, "", @progbits
