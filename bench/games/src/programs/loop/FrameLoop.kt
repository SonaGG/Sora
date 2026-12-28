package gg.sona.sora.games.loop

import gg.sona.sora.games.common.Checksum
import gg.sona.sora.games.common.FrameLog
import gg.sona.sora.games.platform.CollectorStatistics
import gg.sona.sora.games.platform.ThreadClock
import kotlin.time.TimeSource

class FrameLoop(arguments: Array<String>, defaultFrames: Int) {
    private val frames = arguments.getOrNull(0)?.toInt() ?: defaultFrames
    private val warmup = arguments.getOrNull(1)?.toInt() ?: (frames / 4)
    private val elapsed = FrameLog(warmup, frames)
    private val whole = FrameLog(warmup, frames)
    private val busy = FrameLog(warmup, frames)
    private val clock = ThreadClock()
    private val collector = CollectorStatistics()

    val last get() = elapsed.total - 1

    fun run(prepare: (Int) -> Unit = {}, frame: (Int) -> Unit) {
        for (index in 0..last) {
            if (index == warmup) collector.start()
            val beginning = TimeSource.Monotonic.markNow()
            prepare(index)
            val start = TimeSource.Monotonic.markNow()
            val cycles = clock.read()
            frame(index)
            busy.add(clock.read() - cycles)
            elapsed.add(start.elapsedNow().inWholeNanoseconds)
            whole.add(beginning.elapsedNow().inWholeNanoseconds)
            collector.sample()
        }
    }

    fun report(checksum: Checksum) {
        println(elapsed.summary("frame"))
        println(whole.summary("whole"))
        println(busy.summary("cycles"))
        println("gc ${collector.summary()}")
        println("checksum $checksum")
    }
}
