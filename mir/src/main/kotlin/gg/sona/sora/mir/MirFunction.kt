package gg.sona.sora.mir

class MirFunction(
    val name: String,
    val returnType: MirType,
    val parameterTypes: List<MirType>,
    flags: Int,
    val copies: List<ParameterCopy> = emptyList(),
    val results: List<MirType> = emptyList(),
) {
    var flags = flags
        private set

    var heads = IntBuffer(64)
        private set
    var first = IntBuffer(64)
        private set
    var second = IntBuffer(64)
        private set
    var third = IntBuffer(64)
        private set
    var blockStarts = IntBuffer()
        private set
    var extra = IntBuffer()
        private set

    var sources: SourceTable? = null
        private set
    var locations = IntBuffer(0)
        private set
    var location = 0

    var origin: String? = null

    var identity = 0L

    val line: Int get() = sources?.scopes?.takeIf { it.size > 0 }?.get(SourceTable.LINE_WORD) ?: 0

    val isForced: Boolean get() = flags and FunctionFlag.ALWAYS_INLINE.mask != 0

    val isDeclaration: Boolean get() = blockStarts.size == 0

    val isEmptied: Boolean get() = heads.size == 1 && op(0) == MirOp.UNREACHABLE

    fun op(instruction: Int): MirOp = OPS[heads[instruction] and 0xFF]

    fun type(instruction: Int): MirType = TYPES[heads[instruction] ushr 8 and 0xFF]

    fun detail(instruction: Int): Int = heads[instruction] ushr 16

    fun add(flag: FunctionFlag) {
        flags = flags or flag.mask
    }

    fun remove(flag: FunctionFlag) {
        flags = flags and flag.mask.inv()
    }

    fun adopt(body: MirFunction) {
        heads = body.heads
        first = body.first
        second = body.second
        third = body.third
        blockStarts = body.blockStarts
        extra = body.extra
        sources = body.sources
        locations = body.locations
    }

    fun duplicate(): MirFunction {
        val copy = MirFunction(name, returnType, parameterTypes, flags, copies, results)
        copy.adopt(this)
        copy.heads = heads.copy()
        copy.first = first.copy()
        copy.second = second.copy()
        copy.third = third.copy()
        copy.origin = origin
        copy.identity = identity
        return copy
    }

    fun emptied(): MirFunction {
        val result = undefined()
        val builder = MirBuilder(result)
        builder.startBlock()
        builder.unreachable()
        result.trim()
        return result
    }

    fun undefined(): MirFunction {
        val result = MirFunction(name, returnType, parameterTypes, flags, copies, results)
        result.origin = origin
        result.identity = identity
        return result
    }

    fun trim() {
        listOf(heads, first, second, third, blockStarts, extra, locations).forEach(IntBuffer::trim)
        sources?.trim()
    }

    fun redirect(call: Int, callee: Int) {
        first[call] = callee
    }

    fun fold(condition: Int, value: Boolean) {
        heads[condition] = MirOp.CONST.ordinal or (MirType.I1.ordinal shl 8)
        first[condition] = if (value) 1 else 0
        second[condition] = 0
        third[condition] = 0
    }

    fun replaceWithConstant(instruction: Int, value: Long) {
        heads[instruction] = MirOp.CONST.ordinal or (type(instruction).ordinal shl 8)
        first[instruction] = value.toInt()
        second[instruction] = (value ushr Int.SIZE_BITS).toInt()
        third[instruction] = 0
    }

    fun keepStable(load: Int, stability: Int) {
        third[load] = stability
    }

    fun trace(table: SourceTable) {
        sources = table
        locations = IntBuffer(64)
        repeat(heads.size) { locations.add(location) }
    }

    fun operand(instruction: Int, index: Int): Int = when (index) {
        0 -> first[instruction]
        1 -> second[instruction]
        else -> third[instruction]
    }

    inline fun forEachOperand(instruction: Int, action: (Int) -> Unit) {
        val op = op(instruction)
        when {
            op == MirOp.RET -> if (first[instruction] != NO_VALUE) action(first[instruction])
            op == MirOp.PHI -> repeat(second[instruction]) { action(extra[first[instruction] + it * 2 + 1]) }
            else -> {
                repeat(op.operandCount) { action(operand(instruction, it)) }
                if (op.takesList) repeat(third[instruction]) { action(extra[second[instruction] + it]) }
            }
        }
    }

    internal fun append(op: MirOp, type: MirType, detail: Int, a: Int, b: Int, c: Int): Int {
        first.add(a)
        second.add(b)
        third.add(c)
        if (sources != null) locations.add(location)
        return heads.add(op.ordinal or (type.ordinal shl 8) or (detail shl 16))
    }

    companion object {
        const val NO_VALUE = -1
        private val OPS = MirOp.entries.toTypedArray()
        private val TYPES = MirType.entries.toTypedArray()
    }
}
