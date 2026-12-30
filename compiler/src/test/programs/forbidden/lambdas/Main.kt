package forbidden.lambdas

import gg.sona.sora.NoAllocation

private val actions = ArrayDeque<() -> Int>()

@NoAllocation
private fun schedule(value: Int) {
    actions[0] = { value * 2 }
}

fun main() {
    actions.add { 1 }
    schedule(readln().toInt())
    println(actions.sumOf { it() })
}
