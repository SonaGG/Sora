@file:OptIn(ExperimentalNativeApi::class, NativeRuntimeApi::class, ExperimentalStdlibApi::class)
package collector

import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ref.WeakReference
import kotlin.native.ref.createCleaner
import kotlin.native.runtime.Debugging
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi
import platform.posix.usleep

var held: Node? = null
var cleaned = 0

fun chain(length: Int): Node {
    var node = Node(null, 0)
    for (index in 1..<length) node = Node(node, index)
    return node
}

fun abandoned(): WeakReference<Node> {
    val node = chain(20_000)
    held = node
    GC.collect()
    held = null
    return WeakReference(node)
}

fun abandonCleaner() {
    val cleaner = createCleaner(7) {
        GC.collect()
        cleaned = it
    }
    check(cleaner.hashCode() != Int.MIN_VALUE)
}

fun schedules() {
    val kept = chain(10_000)
    val reference = abandoned()
    val epoch = checkNotNull(GC.lastGCInfo).epoch
    GC.schedule()
    var waits = 0
    while (GC.lastGCInfo?.epoch == epoch && waits++ < 1000) usleep(5_000u)
    println(reference.value)
    val statistics = checkNotNull(GC.lastGCInfo).sweepStatistics.getValue("heap")
    println("${statistics.sweptCount >= 19_000} ${statistics.keptCount >= kept.value}")
    repeat(10) { GC.schedule() }
}

fun tunes() {
    println("${GC.autotune} ${GC.targetHeapUtilization} ${GC.maxHeapBytes} ${GC.targetHeapBytes == GC.minHeapBytes}")
    GC.minHeapBytes = 1L shl 30
    GC.collect()
    println(GC.targetHeapBytes)
    GC.minHeapBytes = 0
    GC.maxHeapBytes = 1_000
    GC.collect()
    println(GC.targetHeapBytes <= GC.maxHeapBytes)
    GC.autotune = false
    GC.targetHeapBytes = 12_345
    GC.pauseOnTargetHeapOverflow = true
    println(List(300) { ByteArray(200_000) { 1 } }.sumOf { it.size })
    println("${GC.targetHeapBytes} ${GC.pauseOnTargetHeapOverflow}")
}

fun main() {
    abandonCleaner()
    GC.collect()
    println(cleaned)
    schedules()
    tunes()
    println(Debugging.dumpMemory(-1))
}
