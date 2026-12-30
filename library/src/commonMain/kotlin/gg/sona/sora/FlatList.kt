package gg.sona.sora

public class FlatList<T> @PublishedApi internal constructor(@PublishedApi internal var elements: FlatArray<T>) {
    @PublishedApi internal var count: Int = 0

    public val size: Int get() = count

    public val isEmpty: Boolean get() = size == 0
}
