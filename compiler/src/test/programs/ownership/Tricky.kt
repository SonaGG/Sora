package ownership

import gg.sona.sora.Borrowed

val shared = Handle("global")

fun assignedLater(flag: Boolean): String {
    val handle: Handle
    if (flag) handle = open("left") else handle = open("right")
    val name = handle.name
    handle.close()
    return name
}

fun swapped(): String {
    var first = open("s1")
    var second = open("s2")
    val old = first
    first = second
    second = old
    val names = first.name + second.name
    first.close()
    second.close()
    return names
}

fun drained(): Int {
    var node: Chain? = Chain(4, Chain(5, Chain(6, null)))
    var total = 0
    while (node != null) {
        total += node.value
        node = node.tail()
    }
    return total
}

fun orReturn(flag: Boolean): Int {
    val handle = maybe(flag) ?: return -1
    return handle.finish()
}

fun closedInFinally(fails: Boolean): String {
    var handle: Handle? = null
    try {
        handle = open("late")
        if (fails) error("fails")
        return handle.name
    } catch (failure: IllegalStateException) {
        return failure.message.orEmpty()
    } finally {
        handle?.close()
    }
}

fun nestedLoops(): Int {
    var count = 0
    outer@ for (row in 0..<3) {
        val handle = open("row$row")
        for (column in 0..<3) {
            if (column == row) {
                handle.close()
                continue@outer
            }
            if (row == 2) {
                handle.close()
                break@outer
            }
            handle.write()
            count++
        }
        handle.close()
    }
    return count
}

fun storedLambda(@Borrowed handle: Handle): Int {
    var total = 0
    val add = { total += handle.name.length }
    add()
    add()
    return total
}

fun texts(@Borrowed handle: Handle): String {
    val built = buildString { append(handle.name) }
    val listed = List(2) { handle.name }
    val length = listed.sumOf { it.length + handle.writes }
    return "$built $listed $length ${listed.map { it + handle.name }}"
}

fun caught(): String {
    val handle = open("caught")
    val result = runCatching { handle.name.toInt() }
    handle.close()
    return result.exceptionOrNull()?.message.orEmpty()
}

fun chosen(kind: Int): String = when (val handle = select(kind)) {
    else -> handle.use { it.name }
}

fun repeatedly(): Int {
    var handle = open("again")
    do {
        handle.write()
        if (handle.writes == 2) {
            handle.close()
            handle = open("fresh")
        }
    } while (handle.writes < 1)
    return handle.finish()
}

fun optionalArgument(handle: Handle = open("default")): Int = handle.finish()

fun tricky() {
    show(Registry.main)
    show(shared)
    println(assignedLater(true) + assignedLater(false))
    println(swapped())
    println(drained())
    println(orReturn(true) + orReturn(false))
    println(closedInFinally(true) + closedInFinally(false))
    println(nestedLoops())
    open("lambda").use { println(storedLambda(it)) }
    open("texts").use { println(texts(it)) }
    println(caught())
    println(chosen(2))
    println(repeatedly())
    println(optionalArgument() + optionalArgument(open("given")))
}
