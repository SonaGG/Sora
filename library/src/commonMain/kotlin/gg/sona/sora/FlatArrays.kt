package gg.sona.sora

public inline fun <reified T> FlatArray(size: Int, initialize: (Int) -> T): FlatArray<T> {
    require(size >= 0) { "Negative size $size" }
    val array = createFlatArray<T>(size)
    for (index in 0..<size) setFlatElement(array, index, initialize(index))
    return array
}

public inline operator fun <reified T> FlatArray<T>.get(index: Int): T = getFlatElement(this, index)

public inline operator fun <reified T> FlatArray<T>.set(index: Int, value: T) {
    setFlatElement(this, index, value)
}

public val FlatArray<*>.indices: IntRange get() = 0..<size

public inline fun <reified T> FlatArray<T>.forEach(action: (T) -> Unit) {
    for (index in 0..<size) action(getFlatElement(this, index))
}

public inline fun <reified T> FlatArray<T>.forEachIndexed(action: (Int, T) -> Unit) {
    for (index in 0..<size) action(index, getFlatElement(this, index))
}

public inline fun <reified T> FlatArray<T>.update(index: Int, change: (T) -> T) {
    setFlatElement(this, index, change(getFlatElement(this, index)))
}

public inline fun <reified T> FlatArray<T>.fill(value: T, from: Int = 0, to: Int = size) {
    for (index in from..<to) setFlatElement(this, index, value)
}

public inline fun <reified T> FlatArray<T>.copyInto(target: FlatArray<T>, at: Int = 0, from: Int = 0, to: Int = size): FlatArray<T> {
    require(from in 0..to && at >= 0) { "Can not copy $from..<$to to $at" }
    copyFlatElements(this, from, target, at, to - from)
    return target
}

public inline fun <reified T> FlatArray<T>.copyOf(): FlatArray<T> = copyInto(createFlatArray(size))

public inline fun <reified T> FlatArray<T>.toList(): List<T> = List(size) { getFlatElement(this, it) }
