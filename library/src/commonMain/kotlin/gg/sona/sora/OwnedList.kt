package gg.sona.sora

/**
 * A list that grows and owns its elements, like `Vec` in Rust.
 *
 * Adding a value moves it into the list. [close], [clear], [set] and [removeAll] close what they remove. [removeAt], [swapRemove],
 * [removeLast] and [replace] move an element out, and the caller owns it from then on. Everything else only lends elements.
 *
 * ```kotlin
 * OwnedList<Enemy>().use { enemies ->
 *     enemies.add(Enemy(100))
 *     enemies.updateEach { it.move() }
 *     enemies.removeAll { it.life == 0 }
 * }
 * ```
 *
 * Sora refuses to build programs that change the list while one of its elements is lent.
 *
 * @param T The type of the elements, a class with [Owned].
 * @param capacity The number of elements to make room for.
 * @throws IllegalArgumentException if [capacity] is negative.
 */
@Owned
@Trusted
public class OwnedList<T : AutoCloseable>(capacity: Int = 0) : AutoCloseable {
    private val elements = owning(ReferenceBlock(capacity))

    /** The number of elements. */
    public var size: Int = 0
        private set

    /** Whether the list has no elements. */
    public val isEmpty: Boolean get() = size == 0

    /** The range of valid indices. */
    public val indices: IntRange get() = 0..<size

    /**
     * Lends the element at [index] for reading.
     *
     * @throws IndexOutOfBoundsException if [index] is outside of the list.
     */
    @Borrowed
    public operator fun get(index: Int): T {
        requireIndex(index, size)
        return elementAt(index)
    }

    /**
     * Lends the element at [index] for changing it.
     *
     * @throws IndexOutOfBoundsException if [index] is outside of the list.
     */
    @Borrowed
    @Exclusive
    public fun exclusive(index: Int): T = get(index)

    /** Appends [value]. The room doubles when it is used up. */
    @Exclusive
    public fun add(@Consumes value: T) {
        if (size == elements.size) elements.grow(maxOf(SMALLEST, size * 2))
        elements[size++] = value
    }

    /**
     * Puts [value] at [index] and closes the old element.
     *
     * @throws IndexOutOfBoundsException if [index] is outside of the list. [value] is closed then.
     */
    @Exclusive
    public operator fun set(index: Int, @Consumes value: T): Unit = replace(index, value).close()

    /**
     * Puts [value] at [index] and returns the old element.
     *
     * @throws IndexOutOfBoundsException if [index] is outside of the list. [value] is closed then.
     */
    @Exclusive
    @Owned
    public fun replace(index: Int, @Consumes value: T): T {
        if (index !in indices) value.close()
        val old = get(index)
        elements[index] = value
        return old
    }

    /**
     * Removes and returns the last element.
     *
     * @throws IndexOutOfBoundsException if the list is empty.
     */
    @Exclusive
    @Owned
    public fun removeLast(): T = swapRemove(size - 1)

    /**
     * Removes and returns the element at [index] and moves the later ones forward.
     *
     * @throws IndexOutOfBoundsException if [index] is outside of the list.
     * @see swapRemove
     */
    @Exclusive
    @Owned
    public fun removeAt(index: Int): T {
        val value = get(index)
        elements.shift(index + 1, index, size--)
        return value
    }

    /**
     * Removes and returns the element at [index] and puts the last one in its place.
     *
     * This is faster than [removeAt] for long lists, but changes the order.
     *
     * @throws IndexOutOfBoundsException if [index] is outside of the list.
     */
    @Exclusive
    @Owned
    public fun swapRemove(index: Int): T {
        val value = get(index)
        elements[index] = elements[--size]
        elements[size] = null
        return value
    }

    /** Makes room for at least [capacity] elements in total. */
    @Exclusive
    public fun reserve(capacity: Int) {
        if (capacity > elements.size) elements.grow(capacity)
    }

    /** Closes all elements and keeps the room. */
    @Exclusive
    public fun clear() {
        val count = size
        size = 0
        closeFrom(0, count)
    }

    /**
     * Closes all elements in order.
     *
     * When a `close()` throws, the others are closed too. The first exception is thrown at the end.
     */
    override fun close() {
        try {
            clear()
        } finally {
            elements.dispose()
            reclaim(elements)
        }
    }

    @PublishedApi
    internal val address: Long get() = elements.address

    @PublishedApi
    @Suppress("UNCHECKED_CAST")
    internal val array: Array<Any> get() = elements.elements as Array<Any>

    @PublishedApi
    @Borrowed
    @Suppress("UNCHECKED_CAST")
    internal fun elementIn(array: Array<Any>, address: Long, index: Int): T =
        (if (hasCollector()) array[index] else readReference(address, index)) as T

    @PublishedApi
    @Borrowed
    @Exclusive
    internal fun exclusiveElementIn(array: Array<Any>, address: Long, index: Int): T = elementIn(array, address, index)

    @Borrowed
    @Suppress("UNCHECKED_CAST")
    private fun elementAt(index: Int): T = elements[index] as T

    @PublishedApi
    @Exclusive
    internal fun move(from: Int, to: Int) {
        elements[to] = elements[from]
    }

    @PublishedApi
    @Exclusive
    internal fun closeAt(index: Int): Unit = elementAt(index).close()

    @PublishedApi
    @Exclusive
    internal fun closeGap(from: Int, to: Int) {
        if (from == to) return
        elements.shift(to, from, size)
        size -= to - from
    }

    private fun closeFrom(start: Int, end: Int) {
        var index = start
        try {
            while (index < end) {
                val value = elementAt(index)
                elements[index++] = null
                value.close()
            }
        } catch (failure: Throwable) {
            closeRest(index, end, failure)
        }
    }

    private fun closeRest(start: Int, end: Int, failure: Throwable): Nothing {
        try {
            closeFrom(start, end)
        } catch (other: Throwable) {
            failure.addSuppressed(other)
        }
        throw failure
    }

    private companion object {
        const val SMALLEST = 8
    }
}
