package forbidden.strings

import gg.sona.sora.NoAllocation

@NoAllocation
private fun joined(first: String, second: String): Int = (first + second).length

fun main() = println(joined(readln(), readln()))
