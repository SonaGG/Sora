package gg.sona.sora.runtime

/**
 * Counts and controls the short collections of new objects.
 *
 * [kotlin.native.runtime.GC] does not report these collections. All values count from the start of the program, and reading them
 * allocates nothing. With other compilers the counters stay at zero and the functions do nothing.
 *
 * ```kotlin
 * YoungCollections.reserve(16L * 1024 * 1024)
 * while (isRunning) {
 *     drawFrame()
 *     showFrame()
 *     YoungCollections.collect()
 * }
 * ```
 */
public object YoungCollections {
    /** Whether Sora compiled the program. */
    public val isSupported: Boolean get() = false

    /** The number of young collections. */
    public val count: Long get() = 0

    /** The time that all young collections stopped the program, in nanoseconds. */
    public val totalPauseNanoseconds: Long get() = 0

    /** The time that the longest young collection stopped the program, in nanoseconds. */
    public val longestPauseNanoseconds: Long get() = 0

    /** The bytes that all threads allocated. Every other thread can be up to 32 KB ahead of the value. */
    public val allocatedBytes: Long get() = 0

    /** The bytes that were still in use after their first collection. Every object counts at most once. */
    public val survivingBytes: Long get() = 0

    /** Runs a young collection now, for example after a frame is shown, so that none interrupts the next one. */
    public fun collect() {}

    /** Lets the program allocate at least [bytes] between two young collections. The largest value is 64 MB. */
    @Suppress("UNUSED_PARAMETER")
    public fun reserve(bytes: Long) {}
}
