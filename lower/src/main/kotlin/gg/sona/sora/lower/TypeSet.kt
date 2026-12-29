package gg.sona.sora.lower

internal class TypeSet private constructor(private val types: IntArray, val hasContexts: Boolean) {
    val isUnknown: Boolean get() = this === UNKNOWN

    val isEmpty: Boolean get() = types.isEmpty() && !isUnknown

    val size: Int get() = types.size

    operator fun get(index: Int): Int = types[index]

    operator fun contains(type: Int): Boolean {
        for (known in types) if (known == type) return true
        return false
    }

    fun toList(): List<Int> = types.asList()

    fun join(other: TypeSet, contexts: Contexts): TypeSet {
        if (this === other || other.isEmpty || isUnknown) return this
        if (other.isUnknown) return UNKNOWN
        if (isEmpty) return other
        if (covers(other, contexts)) return this
        val merged = merge(other, contexts, isPlain = false)
        if (merged.size <= LIMIT && merged.contextCount(contexts) <= CONTEXTS) return merged
        val plain = merge(other, contexts, isPlain = true)
        return if (plain.size > LIMIT) UNKNOWN else plain
    }

    private fun contextCount(contexts: Contexts): Int = if (hasContexts) types.count(contexts::isContext) else 0

    private fun covers(other: TypeSet, contexts: Contexts): Boolean {
        for (type in other.types) if (type !in this && (!other.hasContexts || contexts.typeOf(type) !in this)) return false
        return true
    }

    private fun merge(other: TypeSet, contexts: Contexts, isPlain: Boolean): TypeSet {
        val result = IntArray(types.size + other.types.size)
        var count = 0
        var keepsContexts = false
        for (index in result.indices) {
            val original = if (index < types.size) types[index] else other.types[index - types.size]
            val plain = contexts.typeOf(original)
            val type = if (isPlain || plain in this || plain in other) plain else original
            var position = 0
            while (position < count && result[position] != type) position++
            if (position < count) continue
            result[count++] = type
            keepsContexts = keepsContexts || type != plain
        }
        return TypeSet(result.copyOf(count), keepsContexts)
    }

    companion object {
        private const val LIMIT = 8
        private const val CONTEXTS = 4
        val EMPTY = TypeSet(IntArray(0), hasContexts = false)
        val UNKNOWN = TypeSet(IntArray(0), hasContexts = false)

        fun of(type: Int, isContext: Boolean = false): TypeSet = TypeSet(intArrayOf(type), isContext)
    }
}
