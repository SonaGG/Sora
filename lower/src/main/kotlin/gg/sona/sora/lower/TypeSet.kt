package gg.sona.sora.lower

internal class TypeSet private constructor(private val types: IntArray) {
    val isUnknown: Boolean get() = this === UNKNOWN

    val isEmpty: Boolean get() = types.isEmpty() && !isUnknown

    fun forEach(action: (Int) -> Unit) = types.forEach(action)

    fun toList(): List<Int> = types.asList()

    operator fun plus(other: TypeSet): TypeSet {
        if (this === other || isUnknown || other.isEmpty) return this
        if (other.isUnknown || isEmpty) return other
        val added = other.types.filter { it !in types }
        if (added.isEmpty()) return this
        return if (types.size + added.size > LIMIT) UNKNOWN else TypeSet(types + added)
    }

    companion object {
        private const val LIMIT = 8
        val EMPTY = TypeSet(IntArray(0))
        val UNKNOWN = TypeSet(IntArray(0))

        fun of(type: Int): TypeSet = TypeSet(intArrayOf(type))
    }
}
