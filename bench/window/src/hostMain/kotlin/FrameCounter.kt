package window

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos

class FrameCounter {
    var rate by mutableIntStateOf(0)
        private set
    var total = 0
        private set

    suspend fun run(seconds: Int?) {
        val beginning = withFrameNanos { it }
        var start = beginning
        var frames = 0
        while (true) {
            val now = withFrameNanos { it }
            frames++
            total++
            if (now - start >= SECOND) {
                rate = (frames * SECOND / (now - start)).toInt()
                println("frames per second $rate")
                start = now
                frames = 0
            }
            if (seconds != null && now - beginning >= seconds * SECOND) return
        }
    }

    private companion object {
        const val SECOND = 1_000_000_000L
    }
}
