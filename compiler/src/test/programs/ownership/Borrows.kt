package ownership

import gg.sona.sora.Borrowed
import gg.sona.sora.Consumes
import gg.sona.sora.Exclusive

fun longer(@Borrowed first: Handle, @Borrowed second: Handle): Int = maxOf(first.name.length, second.name.length)

fun copy(@Borrowed from: Handle, @Exclusive to: Handle) = to.write(from.writes)

@Borrowed
fun pick(@Borrowed first: Handle, @Borrowed second: Handle, flag: Boolean): Handle = if (flag) first else second

@Exclusive
fun Handle.writeTwice() {
    write()
    write()
}

fun Handle.shout(): String = name.uppercase()

@Consumes
fun Handle.discard() = close()

fun visit(@Borrowed handle: Handle, @Borrowed action: (String) -> Unit) {
    action(handle.name)
    action(handle.title)
}

inline fun twice(action: () -> Unit) {
    action()
    action()
}

fun <T> describe(@Borrowed value: T, @Borrowed text: (Int) -> String): String = text(1)

fun optional(@Borrowed handle: Handle?): String = handle?.name ?: "none"

fun withDefault(@Borrowed handle: Handle, name: String = handle.name): String = name

fun recursive(@Exclusive handle: Handle, depth: Int) {
    if (depth == 0) return
    handle.write()
    recursive(handle, depth - 1)
}

fun borrows() {
    val first = open("one")
    val second = open("three")
    println(longer(first, second))
    println(longer(first, first))
    copy(first, second)
    first.writeTwice()
    println(second.shout())
    show(pick(first, second, flag = false))
    val picked = pick(first, second, flag = true)
    println(picked.title)
    visit(first) { println(it + second.name) }
    var count = 0
    visit(first) { count += it.length }
    twice { first.write() }
    twice { count += first.writes }
    println(count)
    println(describe(first) { "$it" })
    println(optional(first) + optional(null))
    println(withDefault(first))
    recursive(first, 3)
    with(first) { println(title) }
    first.run { write() }
    println("${first.title} ${second.title}")
    println(first == second)
    second.discard()
    first.close()
}
