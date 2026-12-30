package rejected.sharing

import gg.sona.sora.parallel
import gg.sona.sora.parallelFor
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

@OptIn(ExperimentalAtomicApi::class)
fun sharesAtomicList(names: AtomicReference<ArrayList<String>>) = parallelFor(0..<3) { names.load().add("$it") }

@OptIn(ExperimentalAtomicApi::class)
fun sharesAtomics(name: AtomicReference<String>, lists: AtomicReference<IntArray>, count: AtomicInt) = parallel {
    job { name.store("${count.load()}") }
    job { println(lists.load()[0]) }
}
