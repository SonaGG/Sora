.intel_syntax noprefix
.text

.globl flint_allocate
.p2align 4
.seh_proc flint_allocate
flint_allocate:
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
    sub rsp, 40
    .seh_stackalloc 40
    .seh_endprologue
    call flint_allocate_slow
    add rsp, 40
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

.globl ___chkstk_ms
.p2align 4
___chkstk_ms:
    push rcx
    push rax
    cmp rax, 4096
    lea rcx, [rsp + 24]
    jb 2f
1:
    sub rcx, 4096
    test [rcx], rcx
    sub rax, 4096
    cmp rax, 4096
    ja 1b
2:
    sub rcx, rax
    test [rcx], rcx
    pop rax
    pop rcx
    ret
