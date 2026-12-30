package gg.sona.sora

import gg.sona.sora.concurrent.JobGroup
import gg.sona.sora.concurrent.JobPool
import gg.sona.sora.concurrent.RangeJob

public val parallelism: Int get() = JobPool.size + 1

public inline fun <R> parallel(@Borrowed action: ParallelScope.() -> R): R = ParallelScope().use { it.action() }

public inline fun parallelFor(range: IntRange, grain: Int = 0, @Borrowed @Sync crossinline action: (Int) -> Unit) {
    parallelRanges(range, grain) { first, last -> for (index in first..last) action(index) }
}

@Trusted
public fun parallelRanges(range: IntRange, grain: Int = 0, @Borrowed @Sync action: (first: Int, last: Int) -> Unit) {
    require(grain >= 0) { "The grain $grain is negative" }
    if (range.isEmpty()) return
    val job = RangeJob(range, if (grain == 0) RangeJob.grainOf(range, parallelism) else grain, action)
    val helpers = minOf(job.chunks - 1, JobPool.size)
    if (helpers == 0) return action(range.first, range.last)
    val group = JobGroup()
    repeat(helpers) { group.start(job) }
    group.run(job)
    group.join()
}
