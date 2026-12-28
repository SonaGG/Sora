package gg.sona.sora.lower

internal class StructureShape(val size: Int, val alignment: Int, val fields: List<StructureField>) {
    fun repeated(count: Int): StructureShape =
        StructureShape(size * count, alignment, List(count) { index -> movedTo(index * size) }.flatten())

    fun movedTo(base: Int): List<StructureField> = fields.map { StructureField(base + it.offset, it.size, it.isFloating) }

    companion object {
        fun scalar(size: Int, isFloating: Boolean = false): StructureShape = StructureShape(size, size, listOf(StructureField(0, size, isFloating)))
    }
}
