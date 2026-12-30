package lists

private fun fill(list: MutableList<Int>, count: Int): String {
    repeat(count) { list.add(it) }
    return "${list.size} ${list.sum()} ${list.lastOrNull()}"
}

private fun failure(action: () -> Unit): String? = try {
    action()
    "none"
} catch (exception: Exception) {
    exception::class.simpleName
}

fun main() {
    for (count in listOf(0, 1, 9, 10, 11, 100)) println(fill(mutableListOf(), count))
    for (capacity in 0..3) println(fill(ArrayList(capacity), 20))
    println(failure { ArrayList<Int>(-1) })
    println(failure { ArrayList<Int>()[0] })
    println(failure { ArrayList<Int>().removeAt(0) })
    println(failure { ArrayList<Int>().first() })
    val first = ArrayList<String>()
    val second = ArrayList<String>()
    first.add(0, "a")
    second.addAll(listOf("b", "c"))
    second.addAll(1, first)
    println("$first $second")
    first.clear()
    first.trimToSize()
    first.ensureCapacity(3)
    first += "d"
    println("$first ${ArrayList<String>() == emptyList<String>()} ${ArrayList<String>().hashCode()} ${ArrayList<String>().toTypedArray().size}")
    val part = ArrayList<Int>().subList(0, 0)
    part.add(5)
    println("$part ${ArrayList<Int>().iterator().hasNext()} ${ArrayList(ArrayList<Int>())}")
    println(ArrayList<Int>().apply { sort(); reverse(); fill(1) })
    println(intArrayOf(4, 5, 6).indices.reversed().toList())
}
