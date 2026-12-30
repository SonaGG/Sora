package ownership

import gg.sona.sora.Borrowed
import gg.sona.sora.Exclusive

fun open(name: String): Handle = Handle(name)

fun show(@Borrowed handle: Handle) = println(handle.describe())

fun fill(@Exclusive handle: Handle, count: Int) {
    for (index in 0..<count) handle.write(index)
}

fun consume(handle: Handle) {
    show(handle)
    handle.close()
}

fun either(flag: Boolean): Handle = if (flag) open("yes") else open("no")

fun select(kind: Int): Handle {
    val handle = when (kind) {
        0 -> open("zero")
        1 -> return open("one")
        else -> open("many")
    }
    handle.write(kind)
    return handle
}

fun maybe(flag: Boolean): Handle? = if (flag) open("some") else null

fun early(limit: Int): Int {
    val handle = open("early")
    for (index in 0..<10) {
        if (index == limit) {
            handle.close()
            return index
        }
        handle.write()
    }
    return handle.finish()
}

fun guarded(fails: Boolean): String {
    val handle = open("guarded")
    try {
        if (fails) error("failed ${handle.name}")
        return handle.describe()
    } catch (failure: IllegalStateException) {
        return failure.message.orEmpty()
    } finally {
        handle.close()
    }
}

fun loops(): Int {
    var total = 0
    for (index in 0..<3) {
        val handle = open("loop$index")
        handle.write(index)
        if (index == 1) {
            handle.close()
            continue
        }
        total += handle.finish()
    }
    return total
}

fun replaced(): String {
    var handle = open("a")
    for (index in 0..<3) {
        val name = "${handle.name}$index"
        handle = handle.renamed(name)
    }
    val name = handle.name
    handle.close()
    return name
}

fun moves() {
    val first = open("first")
    first.write()
    show(first)
    fill(first, 4)
    val second = first
    consume(second)
    either(true).close()
    either(false).use { println(it.describe()) }
    for (kind in 0..2) select(kind).close()
    maybe(true)?.close()
    maybe(false)?.close()
    val possible = maybe(true)
    if (possible != null) {
        show(possible)
        possible.close()
    }
    val certain = maybe(true) ?: open("other")
    certain.close()
    println(early(3))
    println(early(20))
    println(guarded(true))
    println(guarded(false))
    println(loops())
    println(replaced())
    open("applied").apply { write(3) }.also { show(it) }.close()
    val length = open("let").let { handle ->
        show(handle)
        handle.finish()
    }
    println(length)
    listOf(1, 2, 3).forEach { number -> open("each$number").use { it.write(number) } }
}

fun fields() {
    val pair = HandlePair(open("p"), open("q"))
    pair.writeBoth()
    show(pair.first)
    pair.replaceFirst(open("r")).close()
    pair.keep(open("s"))
    pair.keep(open("t"))
    println(pair.names)
    pair.close()
    HandlePair(open("u"), open("v")).takeFirst().close()
}
