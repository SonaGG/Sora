package gg.sona.sora

public class FlatArray<T> @PublishedApi internal constructor(@PublishedApi internal val boxed: Array<Any?>) {
    public val size: Int get() = sizeOfFlatArray(this)
}
