package gg.sona.sora

@Borrowed
@Trusted
public class Slice<T> @PublishedApi internal constructor(@PublishedApi internal val buffer: NativeBuffer<T>, @PublishedApi internal val from: Int, to: Int) {
    public val size: Int = to - from

    init {
        if (from < 0 || to < from || to > buffer.size) throw IndexOutOfBoundsException("$from..<$to of ${buffer.size} elements")
    }

    @Borrowed
    public fun slice(from: Int = 0, to: Int = size): Slice<T> = part(from, to)

    @Borrowed
    @Exclusive
    public fun exclusiveSlice(from: Int = 0, to: Int = size): Slice<T> = part(from, to)

    private fun part(from: Int, to: Int): Slice<T> {
        requirePosition(from, size)
        requirePosition(to, size)
        return Slice(buffer, this.from + from, this.from + to)
    }
}
