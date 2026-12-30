package gg.sona.sora

/**
 * A list that grows and stores its elements like a [FlatArray].
 *
 * It is not a [List], because that interface needs objects. Adding or removing elements while visiting them is not supported.
 *
 * ```kotlin
 * val particles = FlatList<Particle>(capacity = 256)
 * particles += Particle(position, life = 1f)
 * particles.removeAll { it.life <= 0f }
 * ```
 */
public class FlatList<T> @PublishedApi internal constructor(@PublishedApi internal var elements: FlatArray<T>) {
    @PublishedApi internal var count: Int = 0

    /** The number of elements. */
    public val size: Int get() = count

    /** Whether the list has no elements. */
    public val isEmpty: Boolean get() = size == 0
}
