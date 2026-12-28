package gg.sona.sora.mir

class MirFunction(
    val name: String,
    val returnType: MirType,
    val parameterTypes: List<MirType>,
    val flags: Int,
) {
    val heads = IntBuffer(64)
    val first = IntBuffer(64)
    val second = IntBuffer(64)
    val third = IntBuffer(64)
    val blockStarts = IntBuffer()
    val extra = IntBuffer()

    val isDeclaration: Boolean get() = blockStarts.size == 0

    fun op(instruction: Int): MirOp = OPS[heads[instruction] and 0xFF]

    fun type(instruction: Int): MirType = TYPES[heads[instruction] ushr 8 and 0xFF]

    internal fun append(op: MirOp, type: MirType, detail: Int, a: Int, b: Int, c: Int): Int {
        first.add(a)
        second.add(b)
        third.add(c)
        return heads.add(op.ordinal or (type.ordinal shl 8) or (detail shl 16))
    }

    private companion object {
        val OPS = MirOp.entries.toTypedArray()
        val TYPES = MirType.entries.toTypedArray()
    }
}
