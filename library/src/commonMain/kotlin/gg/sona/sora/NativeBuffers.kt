package gg.sona.sora

/**
 * Creates a buffer with [size] elements and sets each one to the result of [initialize] for its index.
 *
 * The memory is freed when [initialize] throws.
 *
 * @throws IllegalArgumentException if [size] is negative.
 */
@Owned
@Trusted
public inline fun <reified T> NativeBuffer(size: Int, @Borrowed initialize: (Int) -> T): NativeBuffer<T> {
    require(size >= 0) { "Negative size $size" }
    val buffer = NativeBuffer<T>(size, sizeOfNativeElement<T>())
    try {
        for (index in 0..<size) buffer[index] = initialize(index)
    } catch (failure: Throwable) {
        buffer.close()
        throw failure
    }
    return buffer
}

/** The range of valid indices. */
public val NativeBuffer<*>.indices: IntRange get() = 0..<size

/**
 * Returns the element at [index].
 *
 * @throws IndexOutOfBoundsException if [index] is outside of the buffer.
 */
public inline operator fun <reified T> NativeBuffer<T>.get(index: Int): T {
    requireIndex(index, size)
    return readNativeElement(boxed, address, index)
}

/**
 * Replaces the element at [index].
 *
 * @throws IndexOutOfBoundsException if [index] is outside of the buffer.
 */
@Exclusive
public inline operator fun <reified T> NativeBuffer<T>.set(index: Int, value: T) {
    requireIndex(index, size)
    writeNativeElement(boxed, address, index, value)
}

/** Sets every element to [value]. */
@Exclusive
public inline fun <reified T> NativeBuffer<T>.fill(value: T) {
    for (index in 0..<size) this[index] = value
}

/** Calls [action] with every element in order. */
public inline fun <reified T> NativeBuffer<T>.forEach(@Borrowed action: (T) -> Unit) {
    for (index in 0..<size) action(this[index])
}

/** Calls [action] with the index and value of every element in order. */
public inline fun <reified T> NativeBuffer<T>.forEachIndexed(@Borrowed action: (Int, T) -> Unit) {
    for (index in 0..<size) action(index, this[index])
}

/**
 * Replaces the element at [index] with the result of [change] for its old value.
 *
 * @throws IndexOutOfBoundsException if [index] is outside of the buffer.
 */
@Exclusive
public inline fun <reified T> NativeBuffer<T>.update(index: Int, @Borrowed change: (T) -> T) {
    this[index] = change(this[index])
}

/** Returns a new list with the elements as objects. */
public inline fun <reified T> NativeBuffer<T>.toList(): List<T> = List(size) { this[it] }

/**
 * Divides the buffer and runs [action] for the parts on several threads. Returns after all of them ended.
 *
 * Each call gets its own part, so it can change it freely. `start` is the index of the first element of `slice` in the buffer.
 *
 * @param grain The number of elements in a part. Zero picks about four parts for each thread.
 * @throws IllegalArgumentException if [grain] is negative.
 */
@Exclusive
@Trusted
public fun <T> NativeBuffer<T>.parallelSlices(grain: Int = 0, @Exclusive @Sync action: (start: Int, slice: Slice<T>) -> Unit): Unit =
    parallelRanges(0..<size, grain) { first, last -> action(first, exclusiveSlice(first, last + 1)) }

/**
 * Sets every element to the result of [value] for its index, with several threads.
 *
 * @param grain The number of elements that a thread takes at once. Zero picks about four parts for each thread.
 * @throws IllegalArgumentException if [grain] is negative.
 */
@Exclusive
@Trusted
public inline fun <reified T> NativeBuffer<T>.parallelFill(grain: Int = 0, @Borrowed @Sync crossinline value: (Int) -> T): Unit =
    parallelFor(indices, grain) { this[it] = value(it) }
