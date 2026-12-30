package forbidden.returned

import gg.sona.sora.NoAllocation

private var last: Any? = null

@NoAllocation
private fun split(value: Int): Pair<Int, Int> = Pair(value / 1000, value)

fun main() {
    last = split(readln().toInt())
    println(last)
}
