@file:OptIn(ExperimentalAtomicApi::class)

package sharing

import gg.sona.sora.Arc
import gg.sona.sora.Borrowed
import gg.sona.sora.Mutex
import gg.sona.sora.parallel
import gg.sona.sora.parallelFill
import gg.sona.sora.parallelFor
import gg.sona.sora.parallelRanges
import gg.sona.sora.parallelism
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch

fun arcs() {
    val closed = AtomicInt(0)
    val first = Arc(Texture(3, closed))
    val second = first.clone()
    println(second.value.area)
    second.close()
    println(closed.load())
    val weak = first.downgrade()
    weak.upgrade()?.use { println(it.value.id) }
    first.close()
    println(closed.load())
    println(weak.upgrade()?.use { it.value.id })
    val alone = Arc(Texture(4, closed))
    alone.unwrap()?.use { println(it.area) }
    val shared = Arc(Texture(5, closed))
    val other = shared.clone()
    println(shared.unwrap()?.use { it.area })
    other.unwrap()?.use { println(it.area) }
    println(closed.load())
    val settings = Arc(Settings(640, "main"))
    println(settings.value)
    settings.close()
}

fun misuse() {
    val broken = Arc(Settings(1, "a"))
    val hidden: AutoCloseable = Unchecked(broken)
    hidden.close()
    println(runCatching { hidden.close() }.exceptionOrNull()?.message)
}

fun clonesInThreads() {
    val closed = AtomicInt(0)
    val reads = AtomicLong(0)
    repeat(20) { round ->
        val shared = Arc(Texture(round, closed))
        val weak = shared.downgrade()
        parallel {
            repeat(8) {
                val own = shared.clone()
                job {
                    repeat(2000) {
                        val copy = own.clone()
                        reads.fetchAndAdd(copy.value.id.toLong())
                        copy.close()
                        weak.upgrade()?.close()
                    }
                    own.close()
                }
            }
        }
        check(closed.load() == round)
        shared.close()
        check(weak.upgrade()?.close() == null)
    }
    println("${closed.load()} ${reads.load()}")
}

fun mutexes() {
    val tally = Mutex(Tally())
    parallel {
        repeat(6) { index ->
            job { repeat(1000) { tally.withLock { it.add(index) } } }
        }
    }
    println(tally.withLock { "${it.total} ${it.seen.size}" })
    tally.close()
}

fun borrowsInJobs() {
    val texture = Texture(7, AtomicInt(0))
    val total = AtomicInt(0)
    val width = 3
    parallel {
        job { total.fetchAndAdd(texture.area) }
        job { total.fetchAndAdd(texture.id * width) }
        println("started")
    }
    println(total.load())
    texture.close()
}

fun moves() {
    val closed = AtomicInt(0)
    val texture = Texture(9, closed)
    val result = parallel {
        job { texture.use { check(it.area == 81) } }
        "moved"
    }
    println("$result ${closed.load()}")
}

fun sumOf(@Borrowed texture: Texture, count: Int): Long {
    val sum = AtomicLong(0)
    parallelFor(1..count) { sum.fetchAndAdd(it.toLong() * texture.id) }
    return sum.load()
}

fun ranges() {
    val texture = Texture(2, AtomicInt(0))
    println(sumOf(texture, 100_000))
    println(sumOf(texture, 0))
    texture.close()
    val visits = AtomicInt(0)
    val chunks = AtomicInt(0)
    parallelRanges(5..1004, grain = 100) { first, last ->
        chunks.incrementAndFetch()
        visits.fetchAndAdd(last - first + 1)
    }
    println("${visits.load()} ${chunks.load() in 1..10}")
    parallelRanges(Int.MIN_VALUE..Int.MAX_VALUE) { first, last -> if (first == Int.MIN_VALUE || last == Int.MAX_VALUE) visits.incrementAndFetch() }
    println(visits.load() - 1000 in 1..2)
    val squares = IntArray(10_000)
    squares.parallelFill { it * it }
    println(squares.withIndex().all { (index, value) -> value == index * index })
}

fun nested() {
    val total = AtomicInt(0)
    parallelFor(0..<20, grain = 1) { outer ->
        parallelFor(0..<50, grain = 1) { total.fetchAndAdd(outer * it) }
    }
    println(total.load())
}

fun failures() {
    val finished = AtomicInt(0)
    val failure = runCatching {
        parallel {
            job { error("first job") }
            job { repeat(100_000) { finished.incrementAndFetch() } }
        }
    }.exceptionOrNull()
    println("${failure?.message} ${finished.load()}")
    val body = runCatching {
        parallel {
            job { error("job") }
            if (finished.load() > 0) error("body")
        }
    }.exceptionOrNull()
    println("${body?.message} ${body?.suppressedExceptions?.map { it.message }}")
    println(runCatching { parallelFor(0..<1000) { if (it == 500) error("index $it") } }.exceptionOrNull()?.message)
}

fun many() {
    val total = AtomicInt(0)
    repeat(3000) { round -> parallelFor(0..<64, grain = 8) { total.fetchAndAdd(it and round) } }
    println(total.load())
}

fun main() {
    check(parallelism >= 1)
    arcs()
    misuse()
    clonesInThreads()
    mutexes()
    borrowsInJobs()
    moves()
    ranges()
    nested()
    failures()
    many()
    sharing.porting.main()
}
