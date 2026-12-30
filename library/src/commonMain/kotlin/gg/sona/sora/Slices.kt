package gg.sona.sora

/** The range of valid indices. */
public val Slice<*>.indices: IntRange get() = 0..<size

/**
 * Returns the element at [index].
 *
 * @throws IndexOutOfBoundsException if [index] is outside of the slice.
 */
public inline operator fun <reified T> Slice<T>.get(index: Int): T {
    requireIndex(index, size)
    return readNativeElement(buffer.boxed, buffer.address, from + index)
}

/**
 * Replaces the element at [index].
 *
 * @throws IndexOutOfBoundsException if [index] is outside of the slice.
 */
@Exclusive
public inline operator fun <reified T> Slice<T>.set(index: Int, value: T) {
    requireIndex(index, size)
    writeNativeElement(buffer.boxed, buffer.address, from + index, value)
}

/** Sets every element to [value]. */
@Exclusive
public inline fun <reified T> Slice<T>.fill(value: T) {
    for (index in 0..<size) this[index] = value
}

/** Calls [action] with every element in order. */
public inline fun <reified T> Slice<T>.forEach(@Borrowed action: (T) -> Unit) {
    for (index in 0..<size) action(this[index])
}

/** Calls [action] with the index and value of every element in order. */
public inline fun <reified T> Slice<T>.forEachIndexed(@Borrowed action: (Int, T) -> Unit) {
    for (index in 0..<size) action(index, this[index])
}

/**
 * Replaces the element at [index] with the result of [change] for its old value.
 *
 * @throws IndexOutOfBoundsException if [index] is outside of the slice.
 */
@Exclusive
public inline fun <reified T> Slice<T>.update(index: Int, @Borrowed change: (T) -> T) {
    this[index] = change(this[index])
}

/** Returns a new list with the elements as objects. */
public inline fun <reified T> Slice<T>.toList(): List<T> = List(size) { this[it] }
