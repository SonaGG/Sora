package gg.sona.sora.lower

internal class ObjectFields(
    private val graph: FlowGraph,
    private val contexts: Contexts,
    private val table: FieldTable,
    private val isMissing: ((Int) -> Boolean)?,
) {
    private val read = IntArray(table.count + 1) { NONE }
    private val written = IntArray(table.count + 1) { NONE }
    private val own = HashMap<Int, HashMap<Int, Int>>()
    private val departed = HashSet<Int>()
    private val hollow = HashSet<Int>()

    val isActive: Boolean get() = isMissing != null

    init {
        read[FieldTable.ELEMENTS] = graph.unknown
    }

    fun isDistinct(field: Int): Boolean = isActive && (field == FieldTable.ELEMENTS || table.isDistinct(field))

    fun of(field: Int): Int {
        if (field == 0 || isMissing == null || field != FieldTable.ELEMENTS && !table.isTracked(field)) return graph.unknown
        if (read[field] == NONE) read[field] = create(field)
        return read[field]
    }

    fun of(holder: Int, field: Int, isStore: Boolean): Int {
        if (!contexts.isContext(holder)) return common(field, isStore)
        val fields = own.getOrPut(holder, ::HashMap)
        fields[field]?.let { return it }
        val node = create(field)
        fields[field] = node
        if (holder in departed) expose(node, field)
        return node
    }

    fun common(field: Int, isStore: Boolean): Int {
        if (!isStore) return of(field)
        if (written[field] == NONE) written[field] = graph.node().also { graph.connect(it, of(field)) }
        return written[field]
    }

    fun isHollow(holder: Int): Boolean = holder in hollow

    fun hollow(type: Int): Int = contexts.special(type).also { hollow.add(it) }

    fun leave(holder: Int) {
        if (!contexts.isContext(holder) || holder in hollow || !departed.add(holder)) return
        own[holder]?.entries?.toList()?.forEach { (field, node) -> expose(node, field) }
    }

    private fun create(field: Int): Int = graph.node().also {
        if (field == FieldTable.ELEMENTS || isMissing?.invoke(field) == true) graph.connect(graph.nothing, it)
    }

    private fun expose(node: Int, field: Int) {
        graph.connect(node, of(field))
        graph.connect(common(field, isStore = true), node)
    }

    private companion object {
        const val NONE = -1
    }
}
