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

fun conditionalMove(flag: Boolean) {
    val handle = Handle("a")
    if (flag) consume(handle)
}

fun conditionalUse(flag: Boolean) {
    val handle = Handle("a")
    if (flag) handle.close()
    println(handle.name)
    handle.close()
}

fun leaks() {
    val handle = Handle("a")
    println(handle.name)
}

fun leaksResult() {
    Handle("a")
}

fun leaksEarly(flag: Boolean): Int {
    val handle = Handle("a")
    if (flag) return 1
    handle.close()
    return 2
}

fun leaksWhenThrowing(flag: Boolean) {
    val handle = Handle("a")
    if (flag) throw IllegalStateException("a")
    handle.close()
}

fun leaksWhenFailing(flag: Boolean) {
    val handle = Handle("a")
    if (flag) error("a")
    handle.close()
}

fun leaksWhenCaught() {
    try {
        val handle = Handle("a")
        println(handle.name.toInt())
        handle.close()
    } catch (_: NumberFormatException) {
        println("caught")
    }
}

fun movesInLoop() {
    val handle = Handle("a")
    for (index in 0..<3) consume(handle)
}

fun movesInWhen(kind: Int) {
    val handle = Handle("a")
    when (kind) {
        0 -> handle.close()
        1 -> consume(handle)
        else -> println(kind)
    }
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

fun movesInElvis(other: String?) {
    val handle = Handle("a")
    val name = other ?: handle.finish()
    println(name)
}

fun overwrites() {
    var handle = Handle("a")
    handle = Handle("b")
    handle.close()
}

fun overwritesInLoop() {
    var handle = Handle("a")
    for (index in 0..<2) handle = Handle("b")
    handle.close()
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

fun forgetsNullable(flag: Boolean) {
    val handle = if (flag) Handle("a") else null
    println(handle?.name)
}

fun keepsInList() {
    val handles = listOf(Handle("a"))
    println(handles.size)
}

fun keepsInGeneric(): Any = Handle("a")

fun returnsBorrow(@Borrowed handle: Handle): Handle = handle

fun closesBorrow(@Borrowed handle: Handle) = handle.close()

fun neverUses(handle: Handle) = Unit

var global: Handle = Handle("a")
