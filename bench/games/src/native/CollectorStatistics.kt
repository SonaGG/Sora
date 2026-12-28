package gg.sona.sora.games.platform

import kotlin.native.runtime.GC
import kotlin.native.runtime.GCInfo
import kotlin.native.runtime.NativeRuntimeApi

@OptIn(NativeRuntimeApi::class, ExperimentalStdlibApi::class)
class CollectorStatistics {
    private var firstEpoch = -1L
    private var lastEpoch = 0L
    private var pauses = 0
    private var total = 0L
    private var longest = 0L

    fun start() {
        if (firstEpoch >= 0) return
        firstEpoch = GC.lastGCInfo?.epoch ?: 0
        lastEpoch = firstEpoch
    }

    fun sample() {
        if (firstEpoch < 0) return
        val info = GC.lastGCInfo ?: return
        if (info.epoch == lastEpoch) return
        lastEpoch = info.epoch
        add(info.firstPauseEndTimeNs - info.firstPauseStartTimeNs)
        addSecond(info)
    }

    private fun addSecond(info: GCInfo) {
        val start = info.secondPauseStartTimeNs ?: return
        val end = info.secondPauseEndTimeNs ?: return
        add(end - start)
    }

    private fun add(nanoseconds: Long) {
        pauses++
        total += nanoseconds
        longest = maxOf(longest, nanoseconds)
    }

    fun summary() = "collections=${lastEpoch - maxOf(firstEpoch, 0)} pauses=$pauses total=$total longest=$longest"
}
