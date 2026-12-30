@file:OptIn(ExperimentalAtomicApi::class)

package sharing.porting

import gg.sona.sora.Arc
import gg.sona.sora.Borrowed
import gg.sona.sora.Mutex
import gg.sona.sora.NativeBuffer
import gg.sona.sora.get
import gg.sona.sora.indices
import gg.sona.sora.parallel
import gg.sona.sora.parallelFill
import gg.sona.sora.parallelFor
import gg.sona.sora.parallelSlices
import gg.sona.sora.set
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi

private fun statistics() = Mutex(Statistics()).use { shared ->
    parallelFor(0..<100) { index ->
        shared.withLock {
            val key = "key${index % 3}"
            it.counts[key] = (it.counts[key] ?: 0) + 1
            it.total++
        }
    }
    println(shared.withLock { "${it.total} ${it.counts["key0"]}" })
}

private fun sharedLists() {
    val shared = Arc(Mutex(mutableListOf<Int>()))
    parallel {
        repeat(4) { index ->
            val own = shared.clone()
            job { own.use { it.value.withLock { list -> list.add(index) } } }
        }
    }
    println(shared.value.withLock { it.sum() })
    shared.close()
}

private fun words(words: List<String>) {
    Mutex(HashMap<String, Int>()).use { counts ->
        parallelFor(words.indices, grain = 1) { index -> counts.withLock { it[words[index]] = (it[words[index]] ?: 0) + 1 } }
        for ((word, count) in counts.withLock { it.toList() }.sortedBy { it.first }) println("$word $count")
    }
}

private fun localLists() {
    val all = Mutex(ArrayList<String>())
    parallelFor(0..<4) { row ->
        val own = ArrayList<String>()
        for (column in 0..row) own.add("$row$column")
        all.withLock { it.addAll(own) }
    }
    println(all.withLock { it.sorted() })
    all.close()
    val lists = arrayOfNulls<ArrayList<Int>>(3)
    lists.parallelFill { count -> ArrayList<Int>().also { list -> repeat(count) { list.add(it) } } }
    println(lists.toList())
}

private fun queue() {
    val isStopped = AtomicBoolean(false)
    val sum = AtomicInt(0)
    val queue = Mutex(ArrayDeque<Int>())
    queue.withLock { it.addAll(0..9) }
    parallel {
        repeat(3) {
            job {
                while (!isStopped.load()) {
                    val next = queue.withLock { it.removeFirstOrNull() } ?: break
                    sum.fetchAndAdd(next)
                }
            }
        }
    }
    println(sum.load())
    queue.close()
}

private fun texts() {
    val text = Mutex(StringBuilder())
    val best = Mutex(IntArray(2))
    parallel {
        job { text.withLock { it.append("ab") } }
        job { text.withLock { it.append("cd") } }
    }
    parallelFor(0..9) { index -> best.withLock { it[index % 2] += index } }
    println("${text.withLock { it.toString().length }} ${best.withLock { it.toList() }}")
    text.close()
    best.close()
}

private fun readsArrays(@Borrowed weights: FloatArray) {
    val input = FloatArray(100) { it.toFloat() }
    val output = FloatArray(100)
    val large = AtomicInt(0)
    output.parallelFill { input[it] * weights[it % weights.size] }
    parallelFor(input.indices) { index ->
        if (input[index] > 50f) large.fetchAndAdd(1)
        for (weight in weights) if (weight > 100f) large.fetchAndAdd(1)
        input.forEach { if (it < 0f) large.fetchAndAdd(1) }
    }
    input[0] = 1f
    println("${output[11]} ${large.load()}")
}

private fun readsLists(items: List<Item>, sizes: Map<String, Int>) {
    val sum = AtomicInt(0)
    fun add(value: Int) = sum.fetchAndAdd(value)
    parallelFor(items.indices) { index ->
        val (weight, tags) = items[index]
        add(weight + tags.size)
        add(sizes[tags.first()] ?: 0)
    }
    println(sum.load())
}

private fun buffers() {
    val input = NativeBuffer(1000) { it }
    val output = NativeBuffer(1000) { 0 }
    output.parallelSlices { start, slice -> for (index in slice.indices) slice[index] = input[start + index] * 2 }
    println(output[999])
    input.close()
    output.close()
}

fun main() {
    statistics()
    sharedLists()
    words(listOf("a", "b", "a"))
    localLists()
    queue()
    texts()
    readsArrays(floatArrayOf(1f, 2f))
    readsLists(List(5) { Item(it, listOf("t$it")) }, mapOf("t1" to 100))
    buffers()
}
