package gg.sona.sora.mir

enum class MirOp(val operandCount: Int = 0) {
    PARAM,
    CONST,
    NULL,
    GLOBAL_ADDRESS,
    FUNCTION_ADDRESS,
    ADD(2),
    SUB(2),
    MUL(2),
    SDIV(2),
    UDIV(2),
    SREM(2),
    UREM(2),
    AND(2),
    OR(2),
    XOR(2),
    SHL(2),
    ASHR(2),
    LSHR(2),
    FADD(2),
    FSUB(2),
    FMUL(2),
    FDIV(2),
    FREM(2),
    FNEG(1),
    ICMP(2),
    FCMP(2),
    TRUNC(1),
    ZEXT(1),
    SEXT(1),
    SITOFP(1),
    FPTOSI(1),
    FPEXT(1),
    FPTRUNC(1),
    BITCAST(1),
    OFFSET(1),
    INDEX(2),
    LOAD(1),
    STORE(2),
    DECODE(1),
    ENCODE(1),
    SELECT(3),
    PHI,
    CALL,
    CALL_INDIRECT(1),
    BR,
    COND_BR(1),
    SWITCH(1),
    RET,
    UNREACHABLE,
    THREAD,
    ADDRESS_BITS(1),
    TYPE_WORD(1),
    TO_POINTER(1),
    INVOKE,
    INVOKE_INDIRECT(1),
    UITOFP(1),
    ATOMIC_EXCHANGE(2),
    ATOMIC_ADD(2),
    COMPARE_EXCHANGE(3),
    BY_VALUE(1),
    PACK,
    EXTRACT(1),
    KNOWN(1),
    SUSPEND,
    RESUME(1),
    RESUMED,
    ;

    val isCall: Boolean get() = this == CALL || this == CALL_INDIRECT || isInvoke

    val takesList: Boolean get() = isCall || this == PACK

    val isInvoke: Boolean get() = this == INVOKE || this == INVOKE_INDIRECT

    val isTerminator: Boolean get() = this in BR..UNREACHABLE || isInvoke

    val hasEffect: Boolean get() = isTerminator || isCall || this in EFFECTS

    private companion object {
        val EFFECTS = setOf(STORE, ATOMIC_EXCHANGE, ATOMIC_ADD, COMPARE_EXCHANGE, SUSPEND, RESUME)
    }
}
