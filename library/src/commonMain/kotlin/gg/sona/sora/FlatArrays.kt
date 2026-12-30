package gg.sona.sora

/**
 * Creates an array with [size] elements and sets each one to the result of [initialize] for its index.
 *
 * @throws IllegalArgumentException if [size] is negative.
 */
public inline fun <reified T> FlatArray(size: Int, initialize: (Int) -> T): FlatArray<T> {
    require(size >= 0) { "Negative size $size" }
    val array = createFlatArray<T>(size)
    for (index in 0..<size) setFlatElement(array, index, initialize(index))
    return array
}

/**
 * Returns the element at [index].
 *
 * @throws IndexOutOfBoundsException if [index] is outside of the array.
 */
public inline operator fun <reified T> FlatArray<T>.get(index: Int): T = getFlatElement(this, index)

/**
 * Replaces the element at [index].
 *
 * @throws IndexOutOfBoundsException if [index] is outside of the array.
 */
public inline operator fun <reified T> FlatArray<T>.set(index: Int, value: T) {
    setFlatElement(this, index, value)
}

/** The range of valid indices. */
public val FlatArray<*>.indices: IntRange get() = 0..<size

/** Calls [action] with every element in order. */
public inline fun <reified T> FlatArray<T>.forEach(action: (T) -> Unit) {
    for (index in 0..<size) action(getFlatElement(this, index))
}

/** Calls [action] with the index and value of every element in order. */
public inline fun <reified T> FlatArray<T>.forEachIndexed(action: (Int, T) -> Unit) {
    for (index in 0..<size) action(index, getFlatElement(this, index))
}

/**
 * Replaces the element at [index] with the result of [change] for its old value.
 *
 * @throws IndexOutOfBoundsException if [index] is outside of the array.
 */
public inline fun <reified T> FlatArray<T>.update(index: Int, change: (T) -> T) {
    setFlatElement(this, index, change(getFlatElement(this, index)))
}

/**
 * Sets the elements from [from] up to but without [to] to [value].
 *
 * @throws IndexOutOfBoundsException if the range is outside of the array.
 */
public inline fun <reified T> FlatArray<T>.fill(value: T, from: Int = 0, to: Int = size) {
    for (index in from..<to) setFlatElement(this, index, value)
}

/**
 * Copies the elements from [from] up to but without [to] to position [at] of [target].
 *
 * Both can be the same array, also when the ranges overlap.
 *
 * @return [target].
 * @throws IndexOutOfBoundsException if a range is outside of its array.
 * @throws IllegalArgumentException if a position is negative or the range ends before it starts.
 */
public inline fun <reified T> FlatArray<T>.copyInto(target: FlatArray<T>, at: Int = 0, from: Int = 0, to: Int = size): FlatArray<T> {
    require(from in 0..to && at >= 0) { "Can not copy $from..<$to to $at" }
    copyFlatElements(this, from, target, at, to - from)
    return target
}

/** Returns a new array with the same elements. */
public inline fun <reified T> FlatArray<T>.copyOf(): FlatArray<T> = copyInto(createFlatArray(size))

/** Returns a new list with the elements as objects. */
public inline fun <reified T> FlatArray<T>.toList(): List<T> = List(size) { getFlatElement(this, it) }
