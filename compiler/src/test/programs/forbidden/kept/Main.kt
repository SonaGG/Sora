package forbidden.kept

import gg.sona.sora.NoAllocation

private val kept = arrayOfNulls<Any>(4)

private fun keep(index: Int, value: Int) {
    kept[index] = Entry(value)
}

@NoAllocation
private fun update(value: Int) {
    keep(1, value)
}

fun main() {
    update(readln().toInt())
    println(kept.count { it != null })
}
