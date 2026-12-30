package gg.sona.sora

import gg.sona.sora.concurrent.JobGroup

/** Starts the jobs of [parallel]. */
@Owned
@Trusted
public class ParallelScope @PublishedApi internal constructor() : AutoCloseable {
    private val group = owning(JobGroup())

    /**
     * Runs [action] on another thread, or later on the one that waits.
     *
     * [action] can use values around it that are [Sync], and take over values that are [Send].
     */
    public fun job(@Send @Reclaimed action: () -> Unit): Unit = group.start(action, isReclaimed = true)

    /** Waits until all jobs have ended and throws the first exception of a job that failed. */
    override fun close() {
        group.join()
        group.dispose()
        reclaim(group)
    }
}
