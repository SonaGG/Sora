package gg.sona.sora

public val Slice<*>.indices: IntRange get() = 0..<size

public inline operator fun <reified T> Slice<T>.get(index: Int): T {
    requireIndex(index, size)
    return readNativeElement(buffer.boxed, buffer.address, from + index)
}

@Exclusive
public inline operator fun <reified T> Slice<T>.set(index: Int, value: T) {
    requireIndex(index, size)
    writeNativeElement(buffer.boxed, buffer.address, from + index, value)
}

@Exclusive
public inline fun <reified T> Slice<T>.fill(value: T) {
    for (index in 0..<size) this[index] = value
}

public inline fun <reified T> Slice<T>.forEach(@Borrowed action: (T) -> Unit) {
    for (index in 0..<size) action(this[index])
}

public inline fun <reified T> Slice<T>.forEachIndexed(@Borrowed action: (Int, T) -> Unit) {
    for (index in 0..<size) action(index, this[index])
}

@Exclusive
public inline fun <reified T> Slice<T>.update(index: Int, @Borrowed change: (T) -> T) {
    this[index] = change(this[index])
}

public inline fun <reified T> Slice<T>.toList(): List<T> = List(size) { this[it] }
