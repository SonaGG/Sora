package gg.sona.sora

public inline fun <reified T> FlatList(capacity: Int = 0): FlatList<T> = FlatList(createFlatArray<T>(capacity))

public inline operator fun <reified T> FlatList<T>.get(index: Int): T {
    if (index >= size) throw IndexOutOfBoundsException("Index $index of $size")
    return getFlatElement(elements, index)
}

public inline operator fun <reified T> FlatList<T>.set(index: Int, value: T) {
    if (index >= size) throw IndexOutOfBoundsException("Index $index of $size")
    setFlatElement(elements, index, value)
}

public inline fun <reified T> FlatList<T>.add(value: T) {
    if (size == elements.size) reserve(maxOf(8, size * 2))
    setFlatElement(elements, size, value)
    count++
}

public inline operator fun <reified T> FlatList<T>.plusAssign(value: T): Unit = add(value)

public inline fun <reified T> FlatList<T>.reserve(capacity: Int) {
    if (capacity <= elements.size) return
    val larger = createFlatArray<T>(capacity)
    copyFlatElements(elements, 0, larger, 0, size)
    elements = larger
}

public inline fun <reified T> FlatList<T>.removeLast(): T {
    val value = get(size - 1)
    shrink(size - 1)
    return value
}

public inline fun <reified T> FlatList<T>.removeAt(index: Int): T {
    val value = get(index)
    copyFlatElements(elements, index + 1, elements, index, size - index - 1)
    shrink(size - 1)
    return value
}

public inline fun <reified T> FlatList<T>.swapRemove(index: Int): T {
    val value = get(index)
    set(index, get(size - 1))
    shrink(size - 1)
    return value
}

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

public inline fun <reified T> FlatList<T>.clear(): Unit = shrink(0)

public inline fun <reified T> FlatList<T>.forEach(action: (T) -> Unit) {
    for (index in 0..<size) action(getFlatElement(elements, index))
}

public inline fun <reified T> FlatList<T>.forEachIndexed(action: (Int, T) -> Unit) {
    for (index in 0..<size) action(index, getFlatElement(elements, index))
}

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
