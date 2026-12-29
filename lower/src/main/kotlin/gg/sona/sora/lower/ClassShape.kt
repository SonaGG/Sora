package gg.sona.sora.lower

internal class ClassShape(name: String, parent: ClassShape?, fields: List<Pair<Any, Representation>>, table: FieldTable) {
    val own: List<FieldSlot>
    val layout: ObjectLayout
    private val end: Int

    init {
        val remaining = fields.sortedByDescending { it.second.size }.toMutableList()
        var offset = parent?.end ?: ObjectLayout.HEADER_SIZE
        own = buildList {
            while (remaining.isNotEmpty()) {
                val index = remaining.indexOfFirst { offset % it.second.alignment == 0 }
                if (index < 0) {
                    offset++
                    continue
                }
                val (key, representation) = remaining.removeAt(index)
                add(FieldSlot(key, representation, offset, AliasGroup.field(name, offset), table.next()))
                offset += representation.size
            }
        }
        end = offset
        val references = own.filter { it.representation.isReference }.map { it.offset }
        val size = offset + ObjectLayout.ALIGNMENT - 1 and -ObjectLayout.ALIGNMENT
        layout = ObjectLayout(name, size, parent?.layout?.referenceOffsets.orEmpty() + references)
    }

    val all: List<FieldSlot> = parent?.all.orEmpty() + own

    private val slots = own.associateBy { it.key }

    val outer: FieldSlot? get() = slots[OuterInstance]

    fun slot(key: Any): FieldSlot = slots.getValue(key)

    fun find(key: Any): FieldSlot? = slots[key]
}
