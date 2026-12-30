package gg.sona.sora

/** Calls [action] with every element in order. */
public inline fun <reified T : AutoCloseable> OwnedList<T>.forEach(@Borrowed action: (T) -> Unit) {
    val count = size
    val array = array
    val address = address
    for (index in 0..<count) {
        val element = elementIn(array, address, index)
        action(element)
        stayLent(element)
    }
}

/** Calls [action] with every element in order. It can change the element. */
@Exclusive
public inline fun <reified T : AutoCloseable> OwnedList<T>.updateEach(@Exclusive action: (T) -> Unit) {
    val count = size
    val array = array
    val address = address
    for (index in 0..<count) {
        val element = exclusiveElementIn(array, address, index)
        action(element)
        stayLent(element)
    }
}

/**
 * Closes every element for which [isRemoved] returns `true` and keeps the order of the others.
 *
 * When [isRemoved] or a `close()` throws, the elements that were not visited yet stay in the list.
 */
@Exclusive
public inline fun <reified T : AutoCloseable> OwnedList<T>.removeAll(@Borrowed isRemoved: (T) -> Boolean) {
    val count = size
    val array = array
    val address = address
    var kept = 0
    var next = 0
    try {
        while (next < count) {
            val element = elementIn(array, address, next)
            val isGone = isRemoved(element)
            stayLent(element)
            val index = next++
            if (isGone) closeAt(index) else move(index, kept++)
        }
    } finally {
        closeGap(kept, next)
    }
}

@PublishedApi
@ForceInline
@Suppress("UNUSED_PARAMETER")
internal fun stayLent(@Borrowed element: AutoCloseable): Unit = Unit
