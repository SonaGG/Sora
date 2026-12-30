package gg.sona.sora.lower

internal class ClassShape(
    val name: String,
    val parent: ClassShape?,
    fields: List<Pair<Any, Representation>>,
    table: FieldTable,
    known: Map<Any, FieldSlot> = emptyMap(),
) {
    val own: List<FieldSlot>
    val ownParts: List<FieldSlot>
    val layout: ObjectLayout
    private val end: Int

    init {
        val remaining = fields.flatMap { (key, representation) -> representation.leaves.mapIndexed { index, leaf -> FieldPart(key, index, leaf) } }
            .sortedByDescending { it.representation.size }.toMutableList()
        var offset = parent?.end ?: ObjectLayout.HEADER_SIZE
        val placed = LinkedHashMap<Any, ArrayList<Pair<Int, FieldSlot>>>()
        ownParts = buildList {
            while (remaining.isNotEmpty()) {
                val index = remaining.indexOfFirst { offset % it.representation.alignment == 0 }
                if (index < 0) {
                    offset++
                    continue
                }
                val part = remaining.removeAt(index)
                val origin = known[part.key]
                val slot = FieldSlot(part.key, part.representation, offset, origin?.aliasGroup ?: AliasGroup.field(name, offset), origin?.number ?: table.next())
                add(slot)
                placed.getOrPut(part.key, ::ArrayList).add(part.index to slot)
                offset += part.representation.size
            }
        }
        end = offset
        val representations = fields.toMap()
        own = placed.map { (key, slots) -> joined(key, representations.getValue(key), slots.sortedBy { it.first }.map { it.second }) }
        val references = ownParts.filter { it.representation.isReference }.map { it.offset }
        val size = offset + ObjectLayout.ALIGNMENT - 1 and -ObjectLayout.ALIGNMENT
        layout = ObjectLayout(name, size, parent?.layout?.referenceOffsets.orEmpty() + references)
    }

    val all: List<FieldSlot> = parent?.all.orEmpty() + ownParts

    private val slots = own.associateBy { it.key }

    val outer: FieldSlot? get() = slots[OuterInstance]

    fun slot(key: Any): FieldSlot = slots.getValue(key)

    fun find(key: Any): FieldSlot? = slots[key]

    private fun joined(key: Any, representation: Representation, parts: List<FieldSlot>): FieldSlot {
        val first = parts.first()
        return if (representation.isTuple) FieldSlot(key, representation, first.offset, first.aliasGroup, first.number, parts) else first
    }
}
