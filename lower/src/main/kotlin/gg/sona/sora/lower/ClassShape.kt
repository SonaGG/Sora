package gg.sona.sora.lower

internal class ClassShape(name: String, parent: ClassShape?, fields: List<Pair<Declaration?, Representation>>) {
    val own: List<FieldSlot>
    val layout: ObjectLayout
    private val end: Int

    init {
        val remaining = fields.sortedByDescending { it.second.size }.toMutableList()
        var offset = parent?.end ?: ObjectLayout.HEADER_SIZE
        own = buildList {
            while (remaining.isNotEmpty()) {
                val index = remaining.indexOfFirst { offset % it.second.size == 0 }
                if (index < 0) {
                    offset++
                    continue
                }
                val (declaration, representation) = remaining.removeAt(index)
                add(FieldSlot(declaration, representation, offset))
                offset += representation.size
            }
        }
        end = offset
        val references = own.filter { it.representation == Representation.REFERENCE }.map { it.offset }
        val size = offset + ObjectLayout.ALIGNMENT - 1 and -ObjectLayout.ALIGNMENT
        layout = ObjectLayout(name, size, parent?.layout?.referenceOffsets.orEmpty() + references)
    }

    private val slots = own.associateBy { it.declaration }

    val outer: FieldSlot? get() = slots[null]

    fun slot(field: Declaration): FieldSlot = slots.getValue(field)
}
