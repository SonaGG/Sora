package gg.sona.sora.klib

internal class Schema(
    val message: Message,
    val isUnion: Boolean,
    val coordinates: Coordinates,
    val template: IntArray,
    val absent: Int,
    private val rules: IntArray,
    private val required: Long,
    private val requiresAny: Boolean,
) {
    val isOldReference: Boolean = message.kind in OLD_REFERENCES

    val hasType: Boolean = rules.any { Rule.action(it) == Action.TYPE }

    fun rule(field: Int): Int = if (field < rules.size) rules[field] else Action.UNKNOWN

    fun rules(): List<Int> = rules.filter { it != Action.UNKNOWN }

    fun check(seen: Long) {
        if (seen and required != required) {
            throw MalformedKlibException("$message lacks required field ${(required and seen.inv()).countTrailingZeroBits()}")
        }
        if (requiresAny && seen == 0L) throw MalformedKlibException("$message has no known value")
    }

    private companion object {
        val OLD_REFERENCES = setOf(NodeKind.FUNCTION_REFERENCE, NodeKind.PROPERTY_REFERENCE, NodeKind.LOCAL_DELEGATED_PROPERTY_REFERENCE)
    }
}
