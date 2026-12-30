package gg.sona.sora

/**
 * An array that stores its elements one after the other in memory instead of references to objects.
 *
 * The elements are numbers or value classes, also ones with several properties. Reading and writing needs the exact element type,
 * so functions with a type parameter must be `inline` and `reified`. Every access checks its index. An array that a cast gave the
 * wrong element type throws a [ClassCastException].
 *
 * Another thread can see an element half written. Other compilers store boxed objects.
 *
 * ```kotlin
 * val positions = FlatArray(1000) { Vec3(it.toFloat(), 0f, 0f) }
 * positions.update(3) { it.copy(y = 1f) }
 * ```
 *
 * @see FlatList
 */
public class FlatArray<T> @PublishedApi internal constructor(@PublishedApi internal val boxed: Array<Any?>) {
    /** The number of elements. */
    public val size: Int get() = sizeOfFlatArray(this)
}
