package gg.sona.sora

import gg.sona.sora.concurrent.JobGroup
import gg.sona.sora.concurrent.JobPool
import gg.sona.sora.concurrent.RangeJob

/** The number of threads that can work at once, with the one that calls. */
public val parallelism: Int get() = JobPool.size + 1

/**
 * Runs [action], waits until all jobs that it started have ended, and returns its result.
 *
 * When jobs fail, the first exception is thrown after all of them ended and holds the others as suppressed exceptions. The thread
 * that waits also runs jobs, so jobs can start further jobs. With one processor, everything runs on the calling thread.
 *
 * ```kotlin
 * parallel {
 *     job { draw(first) }
 *     job { draw(second) }
 * }
 * ```
 *
 * @see parallelFor
 */
public inline fun <R> parallel(@Borrowed action: ParallelScope.() -> R): R = ParallelScope().use { it.action() }

/**
 * Runs [action] once for each index in [range] on several threads. Returns after all of them ended.
 *
 * After a failure, parts that did not start yet are skipped, and the first exception is thrown.
 *
 * ```kotlin
 * parallelFor(0..<1000) { index -> update(index) }
 * ```
 *
 * @param grain The number of indices that a thread takes at once. Zero picks about four parts for each thread. Handing over a part
 * costs around a microsecond, so set this when the work for one index is very small.
 * @throws IllegalArgumentException if [grain] is negative.
 */
public inline fun parallelFor(range: IntRange, grain: Int = 0, @Borrowed @Sync crossinline action: (Int) -> Unit) {
    parallelRanges(range, grain) { first, last -> for (index in first..last) action(index) }
}

/**
 * Divides [range] and runs [action] for the parts on several threads. Returns after all of them ended.
 *
 * [action] gets the first and the last index of its part, and both belong to it. After a failure, parts that did not start yet are
 * skipped, and the first exception is thrown.
 *
 * @param grain The number of indices in a part. Zero picks about four parts for each thread.
 * @throws IllegalArgumentException if [grain] is negative.
 */
@Trusted
@ForceInline
public fun parallelRanges(range: IntRange, grain: Int = 0, @Borrowed @Sync action: (first: Int, last: Int) -> Unit): Unit =
    runParts(range.first, range.last, grain, action)

@Trusted
private fun runParts(first: Int, last: Int, grain: Int, @Borrowed @Sync action: (Int, Int) -> Unit) {
    require(grain >= 0) { "The grain $grain is negative" }
    if (first > last) return
    val job = owning(RangeJob(first, last, if (grain == 0) RangeJob.grainOf(first, last, parallelism) else grain, action))
    val helpers = minOf(job.chunks - 1, JobPool.size)
    if (helpers == 0) {
        action(first, last)
    } else {
        val group = owning(JobGroup())
        for (index in 0..<helpers) group.start(job)
        group.run(job)
        group.join()
        group.dispose()
        reclaim(group)
    }
    job.dispose()
    reclaim(job)
}
