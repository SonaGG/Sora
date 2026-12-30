package forbidden.virtual

import gg.sona.sora.NoAllocation

@NoAllocation
private fun evaluate(node: Node): Int = node.evaluate()

fun main() {
    val nodes = listOf(Constant(readln().toInt()), Copied(readln()))
    println(nodes.sumOf { evaluate(it) })
}
