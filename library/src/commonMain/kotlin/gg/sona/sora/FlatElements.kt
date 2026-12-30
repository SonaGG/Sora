package gg.sona.sora

@PublishedApi
internal fun <T> createFlatArray(size: Int): FlatArray<T> = FlatArray(arrayOfNulls(size))

@PublishedApi
internal fun <T> sizeOfFlatArray(array: FlatArray<T>): Int = array.boxed.size

@PublishedApi
@Suppress("UNCHECKED_CAST")
internal fun <T> getFlatElement(array: FlatArray<T>, index: Int): T = array.boxed[index] as T

@PublishedApi
internal fun <T> setFlatElement(array: FlatArray<T>, index: Int, value: T) {
    array.boxed[index] = value
}

@PublishedApi
internal fun <T> copyFlatElements(source: FlatArray<T>, from: Int, target: FlatArray<T>, to: Int, count: Int) {
    source.boxed.copyInto(target.boxed, to, from, from + count)
}

@PublishedApi
internal fun <T> clearFlatElements(array: FlatArray<T>, from: Int, count: Int) {
    array.boxed.fill(null, from, from + count)
}
