package recursion

import kotlin.concurrent.Volatile

abstract class Step {
    abstract fun advance(remaining: Int): Int

    companion object {
        @Volatile
        var isStarted = false

        @Volatile
        var isCancelled = false
    }
}
