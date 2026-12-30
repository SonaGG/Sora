package forbidden.arrays

import gg.sona.sora.NoAllocation

private fun squares(count: Int): IntArray = IntArray(count) { it * it }

@NoAllocation
private fun sum(count: Int): Int = squares(count).sum()

fun main() = println(sum(readln().toInt()))
