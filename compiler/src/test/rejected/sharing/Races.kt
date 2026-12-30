package rejected.sharing

import gg.sona.sora.Borrowed
import gg.sona.sora.Exclusive
import gg.sona.sora.Mutex
import gg.sona.sora.NativeBuffer
import gg.sona.sora.get
import gg.sona.sora.parallel
import gg.sona.sora.parallelFill
import gg.sona.sora.parallelFor

fun change(@Borrowed values: IntArray) = values.fill(1)

fun changesLocalArray() {
    val values = IntArray(3)
    parallelFor(0..2) { values[it] = it }
    parallelFor(0..2) { values.fill(it) }
    parallelFor(0..2) { change(values) }
    parallelFor(0..2) {
        val same = values
        same[0] = it
    }
    parallelFor(0..2) { parallelFor(0..2) { inner -> values[inner] = it } }
}

fun changesExclusiveArray(@Exclusive values: IntArray) = parallelFor(0..2) { values[it] = it }

fun changesWhileFilling(@Exclusive values: IntArray) = values.parallelFill { index -> index.also { values[0] = it } }

fun changesThroughLocalFunction() {
    val values = IntArray(3)
    val names = ArrayList<String>()
    fun set(index: Int) {
        values[index] = index
    }
    fun add(name: String) = names.add(name)
    parallelFor(0..2) { set(it) }
    parallel { job { add("a") } }
}

fun readsWhileCallerChanges() {
    val names = mutableListOf("a")
    val view: List<String> = names
    parallel {
        job { println(view[0]) }
        names.add("b")
    }
}

fun locksCounters() {
    val counters = Mutex(ArrayList<Counter>())
    parallelFor(0..2) { counters.withLock { it.add(Counter()) } }
    counters.close()
}

fun closesInsideLock() {
    val names = Mutex(ArrayList<String>())
    names.withLock { names.close() }
}

fun readsWhileFilling(@Exclusive buffer: NativeBuffer<Int>) {
    val values = IntArray(3)
    values.parallelFill { index -> if (index > 0) values[index - 1] else 0 }
    buffer.parallelFill { index -> if (index > 0) buffer[index - 1] else 0 }
}

fun fillsBorrowed(@Borrowed values: IntArray) = values.parallelFill { it }

fun forgetsNewBuffer() {
    println(NativeBuffer(3) { it }.size)
}

fun changesArrayOfObject(work: Work) = parallelFor(0..2) { work.values[it] = it }
