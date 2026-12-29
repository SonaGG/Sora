package special

val items = List(300) { Item(it, it * 7 % 5, (it * 37 % 101) / 4f, if (it % 9 == 0) null else "n${it * 13 % 17}") }
val order = compareBy<Item> { it.group }.thenByDescending { it.weight }
var replaceable = compareBy<Item> { it.group }

fun ids(list: Iterable<Item>) = list.take(12).map { it.id }

fun sum(list: List<Item>, key: (Item) -> Int): Int {
    var total = 0
    for (item in list) total = total * 3 + key(item)
    return total
}

fun choose(flag: Boolean): (Item) -> Int = if (flag) { item -> item.id } else { item -> item.group }

fun counting(limit: Int, step: (Int) -> Unit) {
    for (index in 0 until limit) step(index)
}

fun descend(depth: Int, list: List<Item>, key: (Item) -> Int): Int =
    if (depth == 0) sum(list, key) else descend(depth - 1, list) { key(it) + depth }

fun failing(list: List<Item>, action: (Item) -> Int): String = try {
    sum(list, action).toString()
} catch (exception: IllegalStateException) {
    "${exception.message}"
}

fun lists() {
    val list = ArrayList<Int>()
    repeat(40) { list.add(it) }
    list.add(0, -1)
    list.add(20, -2)
    list.addAll(5, listOf(7, 8, 9))
    list.removeAt(list.lastIndex)
    println(list)
    val array = IntArray(4) { it }
    println(array.copyInto(IntArray(4), 4, 2, 2).toList())
    println(runCatching { array.copyInto(IntArray(4), 5, 2, 2) }.isFailure)
    println(runCatching { array.copyInto(IntArray(4), 0, 5, 5) }.isFailure)
    println(runCatching { array.copyInto(IntArray(4), -1, 2, 2) }.isFailure)
}

fun main() {
    println(ids(items.sortedBy { it.weight }))
    println(ids(items.sortedWith(order)))
    println(ids(items.sortedWith(order.reversed())))
    println(ids(items.sortedWith(compareBy(nullsLast()) { it.name })))
    println(ids(items.sortedWith(Holder(order).comparator)))
    println(ids(items.sortedWith(replaceable)))
    replaceable = compareByDescending { it.weight }
    println(ids(items.sortedWith(replaceable)))
    for (flag in listOf(true, false)) {
        val rule = Rule({ it.id }, { it.group }, flag)
        println("${sum(items, rule.key)} ${sum(items, rule.changing)} ${sum(items, choose(flag))}")
        rule.changing = { it.id - it.group }
        println(sum(items, rule.changing))
    }
    var seen = 0
    counting(10) { seen += it }
    counting(5) { index -> counting(index) { seen += it * index } }
    println("$seen ${descend(6, items) { it.id }}")
    println(failing(items) { if (it.id == 99) error("Stopped at ${it.id}") else it.id })
    println(items.asSequence().filter { it.group != 2 }.map { it.weight * 2 }.filter { it > 20f }.take(9).toList())
    println(items.groupBy { it.name }.mapValues { it.value.size }.toList().take(6))
    println(items.maxWith(order).id + items.minOf { it.weight }.toInt())
    lists()
}
