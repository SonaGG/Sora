@file:OptIn(ExperimentalStdlibApi::class, NativeRuntimeApi::class)

package statistics

import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi

fun main() {
    val held = List(1000) { "item $it" }
    GC.collect()
    val first = checkNotNull(GC.lastGCInfo)
    println(first.epoch > 0 && first.startTimeNs <= first.firstPauseStartTimeNs && first.firstPauseStartTimeNs < first.endTimeNs)
    println(first.markedCount >= held.size && first.rootSet.stackReferences > 0)
    println(first.memoryUsageAfter.getValue("heap").totalObjectsSizeBytes > 0)
    GC.collect()
    println(checkNotNull(GC.lastGCInfo).epoch > first.epoch)
    check(held.last() == "item 999")
}
