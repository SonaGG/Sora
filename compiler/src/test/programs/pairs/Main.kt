package pairs

private fun churn(rounds: Int): Long {
    var sum = 0L
    repeat(rounds) { sum += Tree.create(10).count() }
    return sum
}

private fun held(depth: Int): Tree {
    val tree = Tree.create(depth)
    check(churn(20) == 40940L)
    return tree
}

private fun chosen(isDeep: Boolean): Tree {
    val tree = if (isDeep) Tree.create(12) else Tree.create(9)
    check(churn(20) == 40940L)
    return tree
}

private fun guarded(depth: Int): Long {
    val tree = try {
        Tree.create(if (depth < 0) error("negative") else depth)
    } catch (_: IllegalStateException) {
        Tree.create(5)
    }
    return churn(20) + tree.count()
}

private fun retained(): Long {
    val retained = Tree.create(12)
    var sum = 0L
    repeat(64) { sum += Tree.create(10).count() }
    return sum + retained.count()
}

fun main() {
    println(retained())
    println(held(11).count())
    println(chosen(true).count())
    println(chosen(false).count())
    println(guarded(8))
    println(guarded(-1))
}
