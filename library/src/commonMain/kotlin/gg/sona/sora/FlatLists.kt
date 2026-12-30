package gg.sona.sora

/** Creates an empty list with room for [capacity] elements. */
public inline fun <reified T> FlatList(capacity: Int = 0): FlatList<T> = FlatList(createFlatArray<T>(capacity))

/**
 * Returns the element at [index].
 *
 * @throws IndexOutOfBoundsException if [index] is outside of the list.
 */
public inline operator fun <reified T> FlatList<T>.get(index: Int): T {
    if (index >= size) throw IndexOutOfBoundsException("Index $index of $size")
    return getFlatElement(elements, index)
}

/**
 * Replaces the element at [index].
 *
 * @throws IndexOutOfBoundsException if [index] is outside of the list.
 */
public inline operator fun <reified T> FlatList<T>.set(index: Int, value: T) {
    if (index >= size) throw IndexOutOfBoundsException("Index $index of $size")
    setFlatElement(elements, index, value)
}

/** Appends [value]. The room doubles when it is used up. */
public inline fun <reified T> FlatList<T>.add(value: T) {
    if (size == elements.size) reserve(maxOf(8, size * 2))
    setFlatElement(elements, size, value)
    count++
}

/** Appends [value]. */
public inline operator fun <reified T> FlatList<T>.plusAssign(value: T): Unit = add(value)

/** Makes room for at least [capacity] elements in total. */
public inline fun <reified T> FlatList<T>.reserve(capacity: Int) {
    if (capacity <= elements.size) return
    val larger = createFlatArray<T>(capacity)
    copyFlatElements(elements, 0, larger, 0, size)
    elements = larger
}

/**
 * Removes and returns the last element.
 *
 * @throws IndexOutOfBoundsException if the list is empty.
 */
public inline fun <reified T> FlatList<T>.removeLast(): T {
    val value = get(size - 1)
    shrink(size - 1)
    return value
}

/**
 * Removes and returns the element at [index] and moves the later ones forward.
 *
 * @throws IndexOutOfBoundsException if [index] is outside of the list.
 * @see swapRemove
 */
public inline fun <reified T> FlatList<T>.removeAt(index: Int): T {
    val value = get(index)
    copyFlatElements(elements, index + 1, elements, index, size - index - 1)
    shrink(size - 1)
    return value
}

/**
 * Removes and returns the element at [index] and puts the last one in its place.
 *
 * This is faster than [removeAt] for long lists, but changes the order.
 *
 * @throws IndexOutOfBoundsException if [index] is outside of the list.
 */
public inline fun <reified T> FlatList<T>.swapRemove(index: Int): T {
    val value = get(index)
    set(index, get(size - 1))
    shrink(size - 1)
    return value
}

/** Removes every element for which [isRemoved] returns `true` and keeps the order of the others. */
public inline fun <reified T> FlatList<T>.removeAll(isRemoved: (T) -> Boolean) {
    var kept = 0
    for (index in 0..<size) {
        val value = getFlatElement(elements, index)
        if (isRemoved(value)) continue
        if (kept != index) setFlatElement(elements, kept, value)
        kept++
    }
    shrink(kept)
}

/** Removes all elements and keeps the room. */
public inline fun <reified T> FlatList<T>.clear(): Unit = shrink(0)

/** Calls [action] with every element in order. */
public inline fun <reified T> FlatList<T>.forEach(action: (T) -> Unit) {
    for (index in 0..<size) action(getFlatElement(elements, index))
}

/** Calls [action] with the index and value of every element in order. */
public inline fun <reified T> FlatList<T>.forEachIndexed(action: (Int, T) -> Unit) {
    for (index in 0..<size) action(index, getFlatElement(elements, index))
}

/** Returns a new array with the elements. */
public inline fun <reified T> FlatList<T>.toFlatArray(): FlatArray<T> {
    val array = createFlatArray<T>(size)
    copyFlatElements(elements, 0, array, 0, size)
    return array
}

@PublishedApi
internal inline fun <reified T> FlatList<T>.shrink(count: Int) {
    clearFlatElements(elements, count, size - count)
    this.count = count
}
