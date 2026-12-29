package gg.sona.sora.lower

internal class TypeSet private constructor(private val types: IntArray) {
    val isUnknown: Boolean get() = this === UNKNOWN

    val isEmpty: Boolean get() = types.isEmpty() && !isUnknown

    val size: Int get() = types.size

    operator fun get(index: Int): Int = types[index]

    operator fun contains(type: Int): Boolean = type in types

    fun toList(): List<Int> = types.asList()

    fun join(other: TypeSet, contexts: Contexts, leave: (Int) -> Unit): TypeSet {
        if (this === other || other.isEmpty) return this
        if (isUnknown || other.isUnknown) return UNKNOWN.also { (if (isUnknown) other else this).types.forEach(leave) }
        if (isEmpty) return other
        if (other.types.all { it in types }) return this
        val merged = absorb((types + other.types).distinct(), contexts, leave)
        if (merged.size <= LIMIT) return settle(merged)
        merged.forEach(leave)
        val plain = merged.map(contexts::typeOf).distinct()
        return if (plain.size > LIMIT) UNKNOWN else settle(plain)
    }

    private fun settle(merged: List<Int>): TypeSet = merged.toIntArray().let { if (it.contentEquals(types)) this else TypeSet(it) }

    private fun absorb(all: List<Int>, contexts: Contexts, leave: (Int) -> Unit): List<Int> = all.filter { type ->
        val isAbsorbed = contexts.isContext(type) && contexts.typeOf(type) in all
        if (isAbsorbed) leave(type)
        !isAbsorbed
    }

    companion object {
        private const val LIMIT = 8
        val EMPTY = TypeSet(IntArray(0))
        val UNKNOWN = TypeSet(IntArray(0))

        fun of(type: Int): TypeSet = TypeSet(intArrayOf(type))
    }
}
