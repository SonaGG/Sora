package gg.sona.sora

import gg.sona.sora.concurrent.allocateMemory
import gg.sona.sora.concurrent.releaseMemory

/**
 * An array outside of the managed heap.
 *
 * The collector never looks at it, and [close] frees the memory at once. The elements are numbers, [Boolean], [Char] or value
 * classes of them. Sora refuses to build a program that stores references in it. Every access checks its index. Other compilers
 * store boxed objects in an ordinary array.
 *
 * ```kotlin
 * NativeBuffer(1000) { Vec3(0f, 0f, 0f) }.use { positions ->
 *     positions[3] = Vec3(1f, 2f, 3f)
 * }
 * ```
 *
 * @see Slice
 */
@Owned
@Send
@Sync
@Trusted
public class NativeBuffer<T> @PublishedApi internal constructor(size: Int, elementSize: Int) : AutoCloseable {
    @PublishedApi
    internal var boxed: Array<Any?>? = if (hasCollector() && elementSize == 0) arrayOfNulls(size) else null
        private set

    @PublishedApi
    internal var address: Long = if (elementSize == 0) 0 else allocateMemory(maxOf(size.toLong() * elementSize, 1L))
        private set

    /** The number of elements, or zero after [close]. */
    public var size: Int = size
        private set

    /**
     * Returns a view for reading the elements from [from] up to but without [to]. It copies nothing.
     *
     * @throws IndexOutOfBoundsException if the range is outside of the buffer.
     */
    @Borrowed
    public fun slice(from: Int = 0, to: Int = size): Slice<T> = Slice(this, from, to)

    /**
     * Returns a view for changing the elements from [from] up to but without [to]. It copies nothing.
     *
     * @throws IndexOutOfBoundsException if the range is outside of the buffer.
     */
    @Borrowed
    @Exclusive
    public fun exclusiveSlice(from: Int = 0, to: Int = size): Slice<T> = Slice(this, from, to)

    /** Frees the memory. */
    override fun close() {
        val memory = address
        size = 0
        boxed = null
        address = 0
        if (memory != 0L) releaseMemory(memory)
    }
}
