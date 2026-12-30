package gg.sona.sora.concurrent

import java.util.concurrent.Semaphore

internal class SemaphoreParker : Parker {
    private val permits = Semaphore(0)

    override fun park() {
        permits.acquireUninterruptibly()
    }

    override fun unpark() {
        permits.release()
    }
}
