.intel_syntax noprefix
.text

.globl sora_test_run
.p2align 4
.seh_proc sora_test_run
sora_test_run:
    push rbx
    .seh_pushreg rbx
    push rbp
    .seh_pushreg rbp
    push rsi
    .seh_pushreg rsi
    push rdi
    .seh_pushreg rdi
    push r12
    .seh_pushreg r12
    push r13
    .seh_pushreg r13
    push r14
    .seh_pushreg r14
    push r15
    .seh_pushreg r15
    sub rsp, 200
    .seh_stackalloc 200
    movaps [rsp + 32], xmm6
    .seh_savexmm xmm6, 32
    movaps [rsp + 48], xmm7
    .seh_savexmm xmm7, 48
    movaps [rsp + 64], xmm8
    .seh_savexmm xmm8, 64
    movaps [rsp + 80], xmm9
    .seh_savexmm xmm9, 80
    movaps [rsp + 96], xmm10
    .seh_savexmm xmm10, 96
    movaps [rsp + 112], xmm11
    .seh_savexmm xmm11, 112
    movaps [rsp + 128], xmm12
    .seh_savexmm xmm12, 128
    movaps [rsp + 144], xmm13
    .seh_savexmm xmm13, 144
    movaps [rsp + 160], xmm14
    .seh_savexmm xmm14, 160
    movaps [rsp + 176], xmm15
    .seh_savexmm xmm15, 176
    .seh_endprologue
    mov [rip + sora_test_stack], rsp
    mov rax, rcx
    mov rcx, rdx
    call rax
sora_test_leave:
    movaps xmm6, [rsp + 32]
    movaps xmm7, [rsp + 48]
    movaps xmm8, [rsp + 64]
    movaps xmm9, [rsp + 80]
    movaps xmm10, [rsp + 96]
    movaps xmm11, [rsp + 112]
    movaps xmm12, [rsp + 128]
    movaps xmm13, [rsp + 144]
    movaps xmm14, [rsp + 160]
    movaps xmm15, [rsp + 176]
    add rsp, 200
    pop r15
    pop r14
    pop r13
    pop r12
    pop rdi
    pop rsi
    pop rbp
    pop rbx
    ret
.seh_endproc

.globl sora_test_abandon
.p2align 4
sora_test_abandon:
    mov rsp, [rip + sora_test_stack]
    jmp sora_test_leave

.bss
.p2align 3
sora_test_stack:
    .quad 0
