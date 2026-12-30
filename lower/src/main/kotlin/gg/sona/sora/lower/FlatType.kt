package gg.sona.sora.lower

internal class FlatType(val element: Representation) {
    val parts: List<FlatPart>
    val size: Int
    val dataOffset: Int

    init {
        var end = 0
        parts = element.leaves.map { leaf -> FlatPart(leaf, aligned(end, leaf.alignment)).also { end = it.offset + leaf.size } }
        val alignment = parts.maxOf { it.representation.alignment }
        size = aligned(end, alignment)
        dataOffset = aligned(ArrayType.LENGTH_OFFSET + Int.SIZE_BYTES, alignment)
    }

    val layout: ObjectLayout
        get() {
            val mask = parts.filter { it.representation.isReference }.sumOf { 1 shl it.offset / Representation.REFERENCE.size }
            return if (element.isReference) ObjectLayout(NAME, dataOffset, elementSize = size, elementsAreReferences = true)
            else ObjectLayout(NAME, dataOffset, elementSize = size, elementMask = mask)
        }

    private fun aligned(offset: Int, alignment: Int): Int = offset + alignment - 1 and -alignment

    private companion object {
        const val NAME = "gg.sona.sora/FlatArray"
    }
}
