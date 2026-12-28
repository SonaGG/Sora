.intel_syntax noprefix
.text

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
