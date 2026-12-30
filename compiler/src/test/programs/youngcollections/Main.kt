package youngcollections

import gg.sona.sora.runtime.YoungCollections

private const val ROUNDS = 400
private const val SIZE = 100_000
private const val KEPT = 64

private var last: Any? = null
private var kept = ArrayList<IntArray>()

private fun allocate(rounds: Int, size: Int) {
    repeat(rounds) { last = ByteArray(size) }
}

fun main() {
    println(YoungCollections.isSupported)
    val count = YoungCollections.count
    val pause = YoungCollections.totalPauseNanoseconds
    val allocated = YoungCollections.allocatedBytes
    allocate(ROUNDS, SIZE)
    val bytes = YoungCollections.allocatedBytes - allocated
    println(YoungCollections.count > count)
    println(YoungCollections.totalPauseNanoseconds > pause)
    println(YoungCollections.longestPauseNanoseconds in 1..YoungCollections.totalPauseNanoseconds)
    println(bytes / (ROUNDS * SIZE.toLong()))
    println(YoungCollections.allocatedBytes == YoungCollections.allocatedBytes)
    val surviving = YoungCollections.survivingBytes
    repeat(KEPT) { kept.add(IntArray(SIZE / 100)) }
    allocate(ROUNDS, SIZE)
    println(YoungCollections.survivingBytes > surviving)
    println(YoungCollections.survivingBytes <= YoungCollections.allocatedBytes)
    println(kept.sumOf { it.size } / KEPT)
    YoungCollections.reserve(32L shl 20)
    YoungCollections.collect()
    val frames = YoungCollections.count
    repeat(10) {
        allocate(200, SIZE)
        YoungCollections.collect()
    }
    val expected = YoungCollections.count - frames == 10L
    val before = YoungCollections.count
    allocate(10, 16)
    val isStressed = YoungCollections.count > before
    println(expected || isStressed)
}
