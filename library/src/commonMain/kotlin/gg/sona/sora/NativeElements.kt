package gg.sona.sora

@PublishedApi
internal fun <T> sizeOfNativeElement(): Int = 0

@PublishedApi
@Suppress("UNCHECKED_CAST")
internal fun <T> readNativeElement(boxed: Array<Any?>?, address: Long, index: Int): T {
    check(address == 0L) { "Memory at $address belongs to another compiler" }
    return checkNotNull(boxed)[index] as T
}

@PublishedApi
internal fun <T> writeNativeElement(boxed: Array<Any?>?, address: Long, index: Int, value: T) {
    check(address == 0L) { "Memory at $address belongs to another compiler" }
    checkNotNull(boxed)[index] = value
}

@PublishedApi
internal fun requireIndex(index: Int, size: Int) {
    if (index < 0 || index >= size) refuseIndex(index, size)
}

@PublishedApi
internal fun requirePosition(index: Int, size: Int) {
    if (index < 0 || index > size) refuseIndex(index, size)
}

@NeverInline
private fun refuseIndex(index: Int, size: Int): Nothing = throw IndexOutOfBoundsException("Index $index of $size elements")
