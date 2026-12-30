package closing.manual

import gg.sona.sora.*

private val counter = IntArray(1)

@NeverInline
private fun item(size: Int): Item = Item(counter, size)

private fun keeps(@Consumes item: Item): Int = item.size

private fun rounds(count: Int): Long {
    var total = 0L
    for (round in 0..<count) {
        val first = item(round)
        var second = item(1)
        if (round % 3 == 0) continue
        second = item(2)
        total += if (round % 2 == 0) keeps(first) else second.size
        val third = if (round % 5 == 0) null else item(round)
        total += third?.size ?: 0
    }
    return total
}

fun main() {
    val text = TextBuffer()
    text.append(rounds(1_000_000))
    text.append(' ')
    text.append(counter[0])
    text.println()
}
