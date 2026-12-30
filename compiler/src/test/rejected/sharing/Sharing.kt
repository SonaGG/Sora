package rejected.sharing

import gg.sona.sora.Arc
import gg.sona.sora.Borrowed
import gg.sona.sora.Exclusive
import gg.sona.sora.Mutex
import gg.sona.sora.ParallelScope
import gg.sona.sora.Send
import gg.sona.sora.parallel
import gg.sona.sora.parallelFor
import rejected.Handle

fun forgetsClone(@Borrowed arc: Arc<Handle>) {
    arc.clone()
}

fun usesAfterClose() {
    val arc = Arc(Handle("a"))
    arc.close()
    println(arc.value.name)
}

fun closesContent(@Borrowed arc: Arc<Handle>) = arc.value.close()

fun changesContent(@Borrowed arc: Arc<Handle>) = arc.value.write()

fun keepsContent(): Any {
    val arc = Arc(Handle("a"))
    val content = arc.value
    arc.close()
    return content.name
}

fun usesAfterMovingIntoArc() {
    val handle = Handle("a")
    val arc = Arc(handle)
    println(handle.name)
    arc.close()
}

fun changesInJob() {
    var count = 0
    parallel { job { count++ } }
    println(count)
}

fun changesInLoop() {
    var count = 0
    parallelFor(0..<10) { count += it }
    println(count)
}

fun sharesMutable() {
    val counter = Counter()
    parallel { job { counter.value++ } }
}

fun sharesArray(values: IntArray) = parallelFor(0..<10) { values[0] = it }

fun sharesOwnedWithMutable(@Borrowed resource: Resource) = parallelFor(0..<10) { println(resource.counter.value + it) }

fun changesInParallel(@Exclusive handle: Handle) = parallelFor(0..<10) { handle.write() }

fun closesInParallel() {
    val handle = Handle("a")
    parallelFor(0..<10) { handle.close() }
}

fun usesWhileJobRuns() {
    val handle = Handle("a")
    parallel {
        job { println(handle.name) }
        handle.write()
    }
    handle.close()
}

fun readsWhileJobChanges() {
    val handle = Handle("a")
    parallel {
        job { handle.write() }
        println(handle.name)
    }
    handle.close()
}

fun changesInTwoJobs() {
    val handle = Handle("a")
    parallel {
        job { handle.write() }
        job { handle.write() }
    }
    handle.close()
}

fun closesWhileJobRuns() {
    val handle = Handle("a")
    parallel {
        job { println(handle.name) }
        handle.close()
    }
}

fun usesAfterMovingIntoJob() {
    val handle = Handle("a")
    parallel { job { handle.close() } }
    println(handle.name)
}

fun forgetsInJob() {
    val handle = Handle("a")
    parallel { job { if (handle.name.isEmpty()) handle.close() } }
}

fun startsInBorrowedScope(@Borrowed scope: ParallelScope, @Borrowed handle: Handle) = scope.job { println(handle.name) }

fun sendsUnsendable() {
    val resource = Resource(Counter())
    parallel { job { resource.close() } }
}

fun usesGlobal() = parallel { job { Globals.count++ } }

fun passesFunction(action: () -> Unit) = parallel { job(action) }

fun callsFunction(action: () -> Unit) = parallel { job { action() } }

fun keepsLocked(@Borrowed mutex: Mutex<Counter>): Int {
    var kept: Counter? = null
    mutex.withLock { kept = it }
    return kept?.value ?: 0
}

fun returnsLocked(@Borrowed mutex: Mutex<Counter>): Int {
    val counter = mutex.withLock { it }
    return counter.value
}

fun closesWhileLocked() {
    val mutex = Mutex(Counter())
    mutex.withLock {
        it.value++
        mutex.close()
    }
}

fun usesAfterMovingIntoMutex() {
    val counter = Counter()
    val mutex = Mutex(counter)
    counter.value++
    mutex.close()
}

fun <T : Any> sharesUnknown(@Borrowed arc: Arc<T>) = parallelFor(0..<2) { println(arc.value.hashCode()) }

fun <@Send T : Any> sends(value: T) = println(value)

fun sendsCounters() = sends(ArrayList<Counter>())
