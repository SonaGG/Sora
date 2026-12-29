package gg.sona.sora.interfaces

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.Snapshot
import kotlin.math.sin
import kotlin.time.TimeSource

class Measurement(private val frames: Int, private val warmup: Int, private val save: (ByteArray) -> Unit) {
    fun run(create: (@Composable () -> Unit) -> FrameHost) {
        val feed = Feed(POSTS)
        val list = LazyListState()
        val start = TimeSource.Monotonic.markNow()
        val host = create { FeedScreen(feed, list) }
        var drawn = host.render(0L).toLong()
        val first = start.elapsedNow().inWholeMicroseconds
        val times = LongArray(frames)
        for (frame in 1..warmup + frames) {
            val mark = TimeSource.Monotonic.markNow()
            feed.advance(frame)
            list.dispatchRawDelta(SPEED * sin(frame / PERIOD).toFloat() + DRIFT)
            Snapshot.sendApplyNotifications()
            drawn += host.render(frame * FRAME_NANOSECONDS)
            if (frame > warmup) times[frame - warmup - 1] = mark.elapsedNow().inWholeNanoseconds
        }
        val image = host.capture()
        host.close()
        save(image)
        report(first, times, drawn, list.firstVisibleItemIndex)
        println("image ${image.contentHashCode()}")
    }

    private fun report(first: Long, times: LongArray, drawn: Long, position: Int) {
        val mean = times.average() / 1000
        times.sort()
        println("first $first")
        println("mean ${mean.toLong()}")
        for ((name, share) in SHARES) println("$name ${times[((times.size - 1) * share).toInt()] / 1000}")
        println("drawn $drawn")
        println("position $position")
    }

    private companion object {
        const val POSTS = 500
        const val SPEED = 40f
        const val DRIFT = 6f
        const val PERIOD = 60.0
        const val FRAME_NANOSECONDS = 16_666_667L
        val SHARES = listOf("p50" to 0.5, "p95" to 0.95, "p99" to 0.99, "p999" to 0.999, "max" to 1.0)
    }
}
