package gg.sona.sora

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

public val NativeBuffer<*>.indices: IntRange get() = 0..<size

public inline operator fun <reified T> NativeBuffer<T>.get(index: Int): T {
    requireIndex(index, size)
    return readNativeElement(boxed, address, index)
}

@Exclusive
public inline operator fun <reified T> NativeBuffer<T>.set(index: Int, value: T) {
    requireIndex(index, size)
    writeNativeElement(boxed, address, index, value)
}

@Exclusive
public inline fun <reified T> NativeBuffer<T>.fill(value: T) {
    for (index in 0..<size) this[index] = value
}

public inline fun <reified T> NativeBuffer<T>.forEach(@Borrowed action: (T) -> Unit) {
    for (index in 0..<size) action(this[index])
}

public inline fun <reified T> NativeBuffer<T>.forEachIndexed(@Borrowed action: (Int, T) -> Unit) {
    for (index in 0..<size) action(index, this[index])
}

@Exclusive
public inline fun <reified T> NativeBuffer<T>.update(index: Int, @Borrowed change: (T) -> T) {
    this[index] = change(this[index])
}

public inline fun <reified T> NativeBuffer<T>.toList(): List<T> = List(size) { this[it] }

@Exclusive
@Trusted
public fun <T> NativeBuffer<T>.parallelSlices(grain: Int = 0, @Exclusive @Sync action: (start: Int, slice: Slice<T>) -> Unit): Unit =
    parallelRanges(0..<size, grain) { first, last -> action(first, exclusiveSlice(first, last + 1)) }

@Exclusive
@Trusted
public inline fun <reified T> NativeBuffer<T>.parallelFill(grain: Int = 0, @Borrowed @Sync crossinline value: (Int) -> T): Unit =
    parallelFor(indices, grain) { this[it] = value(it) }
