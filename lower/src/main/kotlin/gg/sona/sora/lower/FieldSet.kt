package gg.sona.sora.lower

internal class FieldSet private constructor(private val numbers: IntArray) {
    val isEmpty: Boolean get() = numbers.isEmpty()

    operator fun contains(number: Int): Boolean = numbers.binarySearch(number) >= 0

    fun forEach(action: (Int) -> Unit) = numbers.forEach(action)

    operator fun plus(number: Int): FieldSet {
        val position = numbers.binarySearch(number)
        if (position >= 0) return this
        val insertion = -position - 1
        val result = IntArray(numbers.size + 1)
        numbers.copyInto(result, 0, 0, insertion)
        result[insertion] = number
        numbers.copyInto(result, insertion + 1, insertion)
        return FieldSet(result)
    }

    operator fun plus(other: FieldSet): FieldSet {
        if (other.isEmpty || this === other) return this
        if (isEmpty) return other
        val added = other.numbers.filter { it !in this }
        return if (added.isEmpty()) this else FieldSet((numbers + added).apply(IntArray::sort))
    }

    operator fun minus(other: FieldSet): FieldSet = keep { it !in other }

    infix fun and(other: FieldSet): FieldSet = if (this === other) this else keep { it in other }

    override fun equals(other: Any?): Boolean = this === other || other is FieldSet && numbers.contentEquals(other.numbers)

    override fun hashCode(): Int = numbers.contentHashCode()

    private inline fun keep(accepts: (Int) -> Boolean): FieldSet {
        val kept = numbers.filter(accepts)
        return if (kept.size == numbers.size) this else FieldSet(kept.toIntArray())
    }

    companion object {
        val EMPTY = FieldSet(IntArray(0))
    }
}
