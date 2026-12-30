package gg.sona.sora

import gg.sona.sora.concurrent.JobGroup

@Owned
@Trusted
public class ParallelScope @PublishedApi internal constructor() : AutoCloseable {
    private val group = JobGroup()

    public fun job(@Send action: () -> Unit): Unit = group.start(action)

    override fun close(): Unit = group.join()
}
