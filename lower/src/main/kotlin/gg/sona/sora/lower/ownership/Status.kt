package gg.sona.sora.lower.ownership

internal data class Status(val isLive: Boolean = false, val isEmpty: Boolean = false, val gone: Gone? = null) {
    infix fun or(other: Status): Status = Status(isLive || other.isLive, isEmpty || other.isEmpty, gone ?: other.gone)

    companion object {
        val EMPTY = Status(isEmpty = true)
        val BORROWED = Status()
    }
}
