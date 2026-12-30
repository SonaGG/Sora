package forbidden.boxing

import gg.sona.sora.NoAllocation

private val counts = HashMap<Int, Int>()

@NoAllocation
private fun count(value: Int) {
    counts[value] = value
}

fun main() {
    count(readln().toInt())
    println(counts)
}
