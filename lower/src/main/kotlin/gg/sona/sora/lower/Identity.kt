package gg.sona.sora.lower

internal object Identity {
    private const val FACTOR = 1_000_003L

    fun of(vararg parts: Any?): Long = parts.fold(1L) { hash, part -> hash * FACTOR + (part as? Long ?: part.hashCode().toLong()) }
}
