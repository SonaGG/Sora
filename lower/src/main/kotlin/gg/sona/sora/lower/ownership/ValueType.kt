package gg.sona.sora.lower.ownership

internal class ValueType(
    val name: String,
    val ownership: Ownership,
    val isNullable: Boolean = false,
    sending: () -> String? = { null },
    sharing: () -> String? = { null },
    reading: () -> String? = sharing,
    arrays: () -> Boolean = { false },
) {
    val sendObstacle: String? by lazy(LazyThreadSafetyMode.NONE, sending)
    val shareObstacle: String? by lazy(LazyThreadSafetyMode.NONE, sharing)

    val readObstacle: String? by lazy(LazyThreadSafetyMode.NONE, reading)

    val isReadableArray: Boolean by lazy(LazyThreadSafetyMode.NONE, arrays)

    val isOwned: Boolean get() = ownership == Ownership.OWNED

    val isCopied: Boolean get() = ownership == Ownership.NONE && shareObstacle == null

    override fun toString(): String = name

    companion object {
        const val CHANGING = "it is a variable that can change"
    }
}
