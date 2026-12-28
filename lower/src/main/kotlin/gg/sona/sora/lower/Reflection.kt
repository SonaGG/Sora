package gg.sona.sora.lower

internal class Reflection(
    val identity: List<Any>,
    val comparedCount: Int,
    val name: String? = null,
    val returnType: ReflectedType? = null,
) {
    val hash: Int get() = if (name == null) 0 else identity.drop(1).fold(name.hashCode()) { hash, part -> hash * HASH_FACTOR + part.hashCode() }

    companion object {
        const val HASH_FACTOR = 31
    }
}
