package tuples

import gg.sona.sora.*

fun <T> isFlat(value: T): Boolean = value is FlatArray<*>

@Suppress("UNCHECKED_CAST")
fun <T> disguised(array: FlatArray<*>): FlatArray<T> = array as FlatArray<T>

inline fun failure(action: () -> Unit): String = try {
    action()
    "none"
} catch (failure: RuntimeException) {
    failure::class.simpleName.orEmpty()
}

fun flatArrays() {
    val vectors = FlatArray(5) { Vector(it.toFloat()) }
    vectors[2] = vectors[1] + vectors[3] * 2f
    vectors.update(4) { it * 0.5f }
    println(vectors.toList())
    println(vectors.size)
    println(isFlat(vectors))
    val names = FlatArray(3) { Labelled("n$it", Vector(it + 0.5f), List(it) { index -> "t$index" }) }
    val copy = names.copyOf()
    names[0] = Labelled("changed", vectors[2], emptyList())
    println(names.toList())
    println(copy[0])
    names.copyInto(copy, 1, 0, 2)
    println(copy.toList())
    println(FlatArray(4) { it * it }.toList())
    println(FlatArray<Vector?>(3) { if (it == 1) null else Vector.UP }.toList())
    println(FlatArray(2) { Place(Vector(it.toFloat())) }.toList())
    println(FlatArray(3) { it % 2 == 0 }.toList())
    println(FlatArray(2) { Mixed(true, it.toByte(), 'c', 7, 1L shl 33, 0.1, 2f, it) }.toList())
    println(FlatArray(2) { "text$it" }.also { it.fill("same", 1) }.toList())
    println(failure { vectors[5] })
    println(failure { vectors[-1] = Vector.UP })
    println(failure { FlatArray(-1) { 0 } })
    println(failure { disguised<Bounds>(vectors)[0] })
    println(failure { names.copyInto(copy, 1) })
    var total = Vector(0f)
    vectors.forEachIndexed { index, value -> total += value * index.toFloat() }
    println(total)
}

fun flatLists() {
    val list = FlatList<Entry>()
    repeat(20) { list += Entry("k$it", it * 0.5, if (it % 3 == 0) Tag("t$it") else null, it.toByte()) }
    println(list.size)
    println(list[7].key + list[6].tag?.name + list[19].small)
    println(list.removeAt(0).tag?.name)
    println(list.swapRemove(0).key + list[0].key)
    println(list.removeLast().weight)
    list.removeAll { it.tag == null }
    list.forEach { print(it.key + it.tag?.name + " ") }
    println()
    println(list.toFlatArray().size)
    println(failure { list[list.size] })
    list.clear()
    println(list.isEmpty)
    println(failure { list.removeLast() })
}

fun flatSurvivors() {
    val large = FlatArray(30_000) { Entry("k$it", it.toDouble(), null, 1) }
    var last = 0
    repeat(12) { round ->
        for (index in round..<large.size step 997) {
            large[index] = Entry("round$round", index.toDouble(), Tag("tag$index"), round.toByte())
            last = index
        }
        List(2_000) { "garbage$it" }.size
    }
    println(large[last].tag?.name + large[last].key)
    println(large.toList().count { it.tag != null })
    println((0..<large.size).sumOf { large[it].key.length + (large[it].tag?.name?.length ?: 0) })
}
