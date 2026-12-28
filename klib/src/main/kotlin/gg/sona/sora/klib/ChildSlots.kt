package gg.sona.sora.klib

object ChildSlots {
    private val table: Array<IntArray> = NodeKind.entries.map { kind ->
        Message.entries.filter { it.kind == kind }.flatMap(::slotsOf).distinct().toIntArray()
    }.toTypedArray()

    fun of(kind: NodeKind): IntArray = table[kind.ordinal]

    private fun slotsOf(message: Message): List<Int> = Schemas[message].rules().flatMap { rule ->
        when (Rule.action(rule)) {
            Action.MERGE -> slotsOf(Message.entries[Rule.target(rule)])
            Action.CHILD, Action.CHILDREN, Action.OPTIONAL_CHILDREN ->
                if (Rule.target(rule) == Message.ANNOTATION.ordinal) emptyList() else listOf(Rule.slot(rule))
            else -> emptyList()
        }
    }
}
