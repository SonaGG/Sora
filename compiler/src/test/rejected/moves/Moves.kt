package rejected.moves

import gg.sona.sora.Borrowed
import rejected.Handle

fun consume(handle: Handle) = handle.close()

fun useAfterMove() {
    val handle = Handle("a")
    consume(handle)
    println(handle.name)
}

fun useAfterAssignment() {
    val handle = Handle("a")
    val other = handle
    println(handle.name)
    other.close()
}

fun doubleClose() {
    val handle = Handle("a")
    handle.close()
    handle.close()
}

fun conditionalUse(flag: Boolean) {
    val handle = Handle("a")
    if (flag) handle.close()
    println(handle.name)
    handle.close()
}

fun leaksResult() {
    Handle("a")
}

fun movesInLoop() {
    val handle = Handle("a")
    for (index in 0..<3) consume(handle)
}

fun movesInFinally() {
    val handle = Handle("a")
    try {
        consume(handle)
    } finally {
        handle.close()
    }
}

fun movesInInlineLambda() {
    val handle = Handle("a")
    listOf(1, 2).forEach { consume(handle) }
}

fun closesInsideUse() {
    val handle = Handle("a")
    handle.use { it.close() }
}

fun closesAfterUse() {
    val handle = Handle("a")
    handle.use { println(it.name) }
    handle.close()
}

fun keepsInList() {
    val handles = listOf(Handle("a"))
    println(handles.size)
}

fun keepsInGeneric(): Any = Handle("a")

fun returnsBorrow(@Borrowed handle: Handle): Handle = handle

fun closesBorrow(@Borrowed handle: Handle) = handle.close()

var global: Handle = Handle("a")
