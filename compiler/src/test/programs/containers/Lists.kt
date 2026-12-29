package containers

fun growing() {
    val list = mutableListOf<Item>(Apple())
    list.add(Berry("added"))
    list.add(0, Berry("front"))
    list += listOf<Item>(Apple(4), Berry("many"))
    repeat(20) { list.add(Apple(it)) }
    list.add(Berry("end"))
    println("${list[0].name} ${list[2].name} ${list[4].name} ${list.last().name}")
    val built = buildList<Item> {
        add(Apple())
        add(Berry("built"))
    }
    println(built[1].name)
    println(listOf<Item>(Berry("alone"))[0].name)
}

fun rewriting() {
    val list = mutableListOf<Item>(Apple(), Apple(2), Apple(3))
    val iterator = list.listIterator()
    iterator.next()
    iterator.set(Berry("set"))
    iterator.add(Berry("inserted"))
    println("${list[0].name} ${list[1].name}")
    val part = mutableListOf<Item>(Apple(), Apple(2))
    part.subList(1, 2)[0] = Berry("part")
    println(part[1].name)
    val reversed = mutableListOf<Item>(Apple(), Apple(2))
    reversed.asReversed()[0] = Berry("reversed")
    println(reversed[1].name)
    val replaced = mutableListOf<Item>(Apple())
    for (index in replaced.indices) replaced[index] = Berry("replaced")
    println(replaced[0].name)
}

fun ordering() {
    val list = mutableListOf<Item>(Berry("z"), Apple(9), Berry("b"), Apple(1))
    list.sortBy { it.name }
    println(list.joinToString { it.name })
    println(list.sortedWith { left, right -> right.name.compareTo(left.name) }.first().name)
    val array = list.toTypedArray()
    array.sortWith(compareBy { it.name.length })
    println(array.joinToString { it.name })
    val large = MutableList<Item>(50) { if (it % 3 == 0) Berry("c$it") else Apple(it) }
    large.sortByDescending { it.name }
    println("${large.first().name} ${large.last().name}")
    println(listOf(3, 1, 2).sorted() + listOf("b", "a").sorted())
}

@Suppress("UNCHECKED_CAST")
fun casting() {
    val apples = mutableListOf(Apple())
    (apples as MutableList<Item>).add(Berry("cast"))
    println((apples as List<Item>)[1].name)
    val texts = mutableListOf("text")
    (texts as MutableList<Any>).add(5)
    println((texts as List<Any>).map { it.toString().length + it.hashCode() * 0 })
    val array = arrayOf<Any>("text")
    println((array as Array<Any?>).also { it[0] = Berry("array") }.map { (it as Item).name })
}

fun merging(count: Int) {
    val lists = List(6) { mutableListOf<Item>() }
    val first = mutableListOf<Item>(Apple(1))
    val second = mutableListOf<Item>(Apple(2))
    val third = mutableListOf<Item>(Apple(3))
    val fourth = mutableListOf<Item>(Apple(4))
    val fifth = mutableListOf<Item>(Apple(5))
    val sixth = mutableListOf<Item>(Apple(6))
    val all = listOf(first, second, third, fourth, fifth, sixth, lists[0])
    all[count].add(Berry("merged"))
    println(sixth[1].name)
    sixth[0] = Berry("read")
    println(all[count][0].name)
}

fun choosing(flag: Boolean) {
    val left = mutableListOf<Item>(Apple())
    val right = mutableListOf<Item>(Apple(2))
    append(left, right, flag)
    println("${left.last().name} ${right.last().name}")
}

private fun append(left: MutableList<Item>, right: MutableList<Item>, flag: Boolean) {
    val chosen = if (flag) left else right
    chosen.add(Berry("chosen"))
}

fun nesting(depth: Int): MutableList<Any> = if (depth == 0) mutableListOf(Berry("deep")) else mutableListOf(nesting(depth - 1), Apple(depth))

fun deepest(list: List<Any>): String = when (val head = list.first()) {
    is List<*> -> deepest(head.filterNotNull())
    is Item -> head.name
    else -> "nothing"
}

fun implementing() {
    val bag = Bag()
    bag.add(Apple())
    bag += Berry("bagged")
    println(bag.joinToString { it.name })
    println(bag[1].name)
    val queue = ArrayDeque<Item>(listOf(Apple()))
    queue.addFirst(Berry("first"))
    println("${queue.first().name} ${queue.last().name}")
}
