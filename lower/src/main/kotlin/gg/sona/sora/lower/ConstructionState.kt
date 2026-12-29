package gg.sona.sora.lower

internal data class ConstructionState(val stored: FieldSet, val possible: FieldSet, val isEscaped: Boolean = false) {
    fun store(field: Int) = copy(stored = stored + field, possible = possible + field)

    fun merge(other: ConstructionState) = ConstructionState(stored and other.stored, possible + other.possible)

    companion object {
        val INITIAL = ConstructionState(FieldSet.EMPTY, FieldSet.EMPTY)
    }
}
