package gg.sona.sora.lower

internal class StaticObjectWriter(private val program: ProgramLowering, private val memory: EvaluatedMemory, private val name: String) {
    private val written = HashMap<EvaluatedObject, Int>()
    private val waiting = ArrayDeque<EvaluatedObject>()
    private var count = 0

    fun write() {
        for (target in memory.changed) if (target.global != EvaluatedObject.NONE) waiting.add(target)
        while (waiting.isNotEmpty()) {
            val target = waiting.removeFirst()
            program.statics.fill(place(target), target, contents(target))
        }
    }

    private fun contents(target: EvaluatedObject): Map<Int, Int> = buildMap {
        for (offset in offsets(target)) memory.reference(target, offset)?.let { put(offset, place(it)) }
    }

    private fun offsets(target: EvaluatedObject): List<Int> {
        val array = target.array ?: return target.shape?.all.orEmpty().filter { it.representation.isReference }.map { it.offset }
        if (!array.element.isReference) return emptyList()
        return List(target.bytes.getInt(ArrayType.LENGTH_OFFSET)) { array.dataOffset + it * Int.SIZE_BYTES }
    }

    private fun place(target: EvaluatedObject): Int {
        if (target.global != EvaluatedObject.NONE) return target.global
        return written.getOrPut(target) {
            waiting.addLast(target)
            program.statics.reserve("constant:$name#${++count}", target)
        }
    }
}
