package replacement

private var kept: Node? = null

private fun sum(count: Int): Double {
    var point = Point(0.0, 0.0)
    for (index in 1..count) point += Point(index.toDouble(), 0.5)
    return point.x + point.y
}

private fun keepsSome(count: Int): Int {
    var kepts = 0
    for (index in 1..count) {
        val node = Node(index, null)
        if (index % 7 == 0) {
            node.next = kept
            kept = node
            kepts++
        }
        node.value++
    }
    return kepts
}

private fun length(start: Node?): Int = generateSequence(start) { it.next }.sumOf { it.value }

private fun startsEmpty(count: Int): Int {
    var stale = 0
    for (index in 0 until count) {
        val leaf = Leaf(index)
        if (leaf.isMarked || leaf.letter != 'a' || leaf.total != 0L || leaf.label != null || leaf.next != null) stale++
        leaf.isMarked = true
        leaf.letter = 'b'
        leaf.total = index.toLong()
        leaf.label = "leaf $index"
        leaf.next = Node(index, leaf)
        if (leaf.label?.length != "leaf $index".length || leaf.next?.next !== leaf) stale++
    }
    return stale
}

private fun nests(count: Int): Long {
    var total = 0L
    for (index in 0 until count) {
        val outer = Node(index, Node(index + 1, Node(index + 2, null)))
        outer.next = outer.next?.next
        val text = StringBuilder().append(index)
        total += outer.next!!.value + text.length
    }
    return total
}

private fun compares(): String {
    val first = Node(1, null)
    val second = Node(1, null)
    val any: Any = first
    return "${first === second} ${first === any} ${any is Leaf} ${any is Node} ${first == second}"
}

private fun cyclic(): Int {
    val node = Node(5, null)
    node.next = node
    return node.next!!.next!!.value
}

private fun chooses(flag: Boolean): Int {
    val node = if (flag) Node(3, null) else Leaf(4)
    node.value *= 2
    return node.value
}

private fun fails(value: Int): String {
    val node = Leaf(value)
    return try {
        node.label = "before"
        check(value > 2) { "small ${node.value}" }
        node.label = "after"
        "${node.label}"
    } catch (failure: IllegalStateException) {
        "${node.label} ${failure.message}"
    }
}

private fun branches(count: Int): Double {
    var total = 0.0
    for (index in 0 until count) {
        val point = if (index % 3 == 0) Point(index.toDouble(), 1.0) else Point(1.0, index.toDouble())
        val moved = if (index % 2 == 0) point else point + point
        total += moved.x - moved.y
    }
    return total
}

fun main() {
    println(sum(1_000))
    println(keepsSome(1_000))
    println(length(kept))
    println(startsEmpty(500))
    println(nests(500))
    println(compares())
    println(cyclic())
    println("${chooses(true)} ${chooses(false)}")
    println("${fails(1)}, ${fails(3)}")
    println(branches(100))
}
