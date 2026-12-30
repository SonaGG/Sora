package gg.sona.sora.lower.ownership

internal data class Field(val name: String, val owner: String, val ownership: Ownership, val isStatic: Boolean, val isMutable: Boolean, val isExclusive: Boolean = false) {
    fun describe(): String = if (owner.isEmpty()) "the global variable `$name`" else "the field `$name` of $owner"
}
