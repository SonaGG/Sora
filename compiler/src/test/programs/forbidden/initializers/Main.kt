package forbidden.initializers

import gg.sona.sora.NoAllocation

private val names = ArrayList(readln().split(' '))

@NoAllocation
private fun count(): Int = names.size

fun main() = println(count())
