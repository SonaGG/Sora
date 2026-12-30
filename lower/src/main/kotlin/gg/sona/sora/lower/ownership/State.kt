package gg.sona.sora.lower.ownership

internal class State private constructor(
    val cells: LinkedHashMap<Cell, Status>,
    val contents: HashMap<Variable, Content>,
    val holds: LinkedHashSet<Hold>,
) {
    constructor() : this(LinkedHashMap(), HashMap(), LinkedHashSet())

    fun copy(): State = State(LinkedHashMap(cells), HashMap(contents), LinkedHashSet(holds))

    infix fun or(other: State): State {
        val result = copy()
        for ((cell, status) in other.cells) result.cells.merge(cell, status, Status::or)
        for ((variable, content) in other.contents) result.contents.merge(variable, content, Content::or)
        result.holds += other.holds
        return result
    }

    fun change(cell: Cell, change: (Status) -> Status) {
        cells[cell]?.let { cells[cell] = change(it) }
    }

    fun breakLoans(broken: Broken, isAffected: (Loan) -> Boolean) {
        for (entry in contents) {
            val content = entry.value
            if (content.broken == null && content.loans.any(isAffected)) entry.setValue(content.copy(broken = broken))
        }
    }

    override fun equals(other: Any?): Boolean = other is State && cells == other.cells && contents == other.contents && holds == other.holds

    override fun hashCode(): Int = cells.hashCode()

    companion object {
        fun join(left: State?, right: State?): State? = if (left == null || right == null) left ?: right else left or right
    }
}
