package gg.sona.sora

/**
 * A view of a part of a [NativeBuffer]. Its indices start at zero.
 *
 * A slice is a borrow: it can not be stored or outlive the buffer.
 *
 * ```kotlin
 * fun sum(@Borrowed values: Slice<Float>): Float {
 *     var total = 0f
 *     values.forEach { total += it }
 *     return total
 * }
 * ```
 */
@Borrowed
@Trusted
public class Slice<T> @PublishedApi internal constructor(@PublishedApi internal val buffer: NativeBuffer<T>, @PublishedApi internal val from: Int, to: Int) {
    /** The number of elements. */
    public val size: Int = to - from

    init {
        if (from < 0 || to < from || to > buffer.size) throw IndexOutOfBoundsException("$from..<$to of ${buffer.size} elements")
    }

    /**
     * Returns a view for reading a part of this one.
     *
     * @throws IndexOutOfBoundsException if the range is outside of the slice.
     */
    @Borrowed
    public fun slice(from: Int = 0, to: Int = size): Slice<T> = part(from, to)

    /**
     * Returns a view for changing a part of this one.
     *
     * @throws IndexOutOfBoundsException if the range is outside of the slice.
     */
    @Borrowed
    @Exclusive
    public fun exclusiveSlice(from: Int = 0, to: Int = size): Slice<T> = part(from, to)

    private fun part(from: Int, to: Int): Slice<T> {
        requirePosition(from, size)
        requirePosition(to, size)
        return Slice(buffer, this.from + from, this.from + to)
    }
}
