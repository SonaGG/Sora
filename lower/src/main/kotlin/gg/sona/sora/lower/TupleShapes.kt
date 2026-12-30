package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.Modality
import gg.sona.sora.klib.Slot

internal class TupleShapes(private val resolver: Resolver, private val types: TypeMapper) {
    private val known = HashMap<Declaration, List<TupleComponent>?>()

    fun componentsOf(type: Declaration): List<TupleComponent>? {
        if (!type.classFlags.isValue) return null
        if (type in known) return known[type]
        known[type] = null
        return compute(type).also { known[type] = it }
    }

    fun isReturnable(tuple: Representation): Boolean {
        val vectors = VECTOR_LANES.entries.sumOf { (kind, lanes) -> (tuple.parts.count { it.kind == kind } + lanes - 1) / lanes }
        val words = ArrayList<Int>()
        var addresses = 0
        for (part in tuple.parts) {
            if (part.isFloating) continue
            if (part.isReference || part.kind == ValueKind.POINTER) {
                addresses++
                continue
            }
            val open = words.indexOfFirst { aligned(it, part.size) + part.size <= Long.SIZE_BYTES }
            if (open < 0) words.add(part.size) else words[open] = aligned(words[open], part.size) + part.size
        }
        return vectors <= MOST_VECTORS && words.size + addresses <= MOST_WORDS
    }

    private fun compute(type: Declaration): List<TupleComponent>? {
        val fields = type.fields
        val isFlat = type[Slot.UNDERLYING_TYPE] == IrTree.NONE && type.classFlags.modality == Modality.FINAL && resolver.superclass(type) == null
        if (!isFlat || fields.size !in 2..MOST_PARTS) return null
        var count = 0
        val components = fields.map { field -> TupleComponent(field, types.ofField(field), count).also { count += it.representation.leaves.size } }
        val leaves = components.flatMap { it.representation.leaves }
        return components.takeIf { leaves.size <= MOST_PARTS && leaves.none { it.kind == ValueKind.VECTOR } }
    }

    private fun aligned(offset: Int, size: Int): Int = offset + size - 1 and -size

    private companion object {
        const val MOST_PARTS = 16
        const val MOST_WORDS = 3
        const val MOST_VECTORS = 4
        val VECTOR_LANES = mapOf(ValueKind.FLOAT to 4, ValueKind.DOUBLE to 2)
    }
}
