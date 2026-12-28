.intel_syntax noprefix

.section .text.sora_entry, "ax", @progbits
.globl sora_entry
.hidden sora_entry
sora_entry:
    .cfi_startproc
    .cfi_undefined rip
    xor ebp, ebp
    mov r9, rdx
    pop rsi
    mov rdx, rsp
    and rsp, -16
    push rax
    push rsp
    lea rdi, [rip + run]
    lea rcx, [rip + skip]
    xor r8d, r8d
    call [rip + __libc_start_main@GOTPCREL]
    hlt
    .cfi_endproc

run:
    .cfi_startproc
    .cfi_undefined rip
    push rax
    call sora_enter
    .cfi_endproc

skip:
    ret

.section .note.GNU-stack, "", @progbits
