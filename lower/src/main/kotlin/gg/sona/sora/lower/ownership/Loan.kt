package gg.sona.sora.lower.ownership

internal data class Loan(val cell: Cell, val path: List<String>, val access: Mode, val isWhole: Boolean, val type: ValueType) {
    private val owner: Cell get() = cell.parent ?: cell
    private val place: List<String> get() = if (cell.parent == null) path else listOf(cell.name.orEmpty()) + path

    fun describe(): String = if (path.isEmpty()) cell.describe() else "`${(listOf(cell.name ?: "value") + path).joinToString(".")}`"

    fun overlaps(other: Loan): Boolean = owner === other.owner && place.zip(other.place).all { (left, right) -> left == right }

    fun inside(name: String, type: ValueType): Loan =
        copy(path = (path + name).take(DEPTH), access = if (access == Mode.OWNED) Mode.EXCLUSIVE else access, isWhole = false, type = type)

    companion object {
        private const val DEPTH = 4

        fun whole(cell: Cell): Loan = Loan(cell, emptyList(), cell.access, isWhole = true, cell.type)
    }
}
