package compound

import gg.sona.sora.FlatArray
import gg.sona.sora.FlatList
import gg.sona.sora.NativeBuffer
import gg.sona.sora.add
import gg.sona.sora.get
import gg.sona.sora.parallelSlices
import gg.sona.sora.set
import gg.sona.sora.toList

private class World(val offsets: FlatArray<Offset>)

private inline fun <reified T> replace(values: FlatArray<T>, change: (T) -> T) {
    for (index in 0..<values.size) values[index] = change(values[index])
}

private inline fun <reified T> append(values: FlatArray<List<T>>, value: T) {
    values[0] += value
}

private fun arrays() {
    val numbers = FlatArray(4) { it }
    numbers[1] += 5
    numbers[2] *= 7
    numbers[3]++
    println(numbers.toList())
    val halves = FlatArray(2) { it * 0.5f }
    halves[1] -= 2f
    println(halves.toList())
    val world = World(FlatArray(2) { Offset(it.toFloat(), 1f) })
    world.offsets[1] += Offset(2f, 3f)
    replace(world.offsets) { it + it }
    println(world.offsets.toList())
    val texts = FlatArray(2) { listOf("a$it") }
    append(texts, "b")
    println(texts.toList())
}

private fun containers() {
    val list = FlatList<Long>()
    list.add(4)
    list[0] += 5L
    println(list[0])
    val buffer = NativeBuffer(3) { it.toDouble() }
    var next = 0
    for (index in 0..2) buffer[next++] += index + 0.25
    println("$next ${buffer[0]} ${buffer[1]} ${buffer[2]}")
    buffer.parallelSlices(3) { _, slice -> slice[1] /= 2.0 }
    println(buffer[1])
    buffer.close()
}

fun main() {
    arrays()
    containers()
}
