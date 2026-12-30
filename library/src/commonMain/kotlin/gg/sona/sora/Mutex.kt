package gg.sona.sora

import gg.sona.sora.concurrent.Lock

/**
 * Holds a value that one thread uses at a time.
 *
 * The value is only reachable inside [withLock]. Waiting threads continue in no fixed order.
 *
 * ```kotlin
 * val names = Mutex(ArrayList<String>())
 * names.withLock { it.add("a") }
 * names.close()
 * ```
 *
 * @param T The content. It is used by one thread after another, so it must be [Send].
 */
@Owned
@Send
@Sync
public class Mutex<@Send T : Any> @Trusted constructor(@Consumes private val content: T) : AutoCloseable {
    private val lock = owning(Lock())

    /**
     * Waits until no other thread uses the value, runs [action] with it and returns the result.
     *
     * The value can not leave [action]. The lock is released when [action] throws, and the next thread sees the value as
     * it was left. Calling this for the same [Mutex] inside [action] waits forever.
     */
    public inline fun <R> withLock(@Borrowed action: (T) -> R): R {
        val locked = acquire()
        try {
            return action(locked)
        } finally {
            release()
        }
    }

    @Guard
    @PublishedApi
    @Trusted
    internal fun acquire(): T {
        lock.acquire()
        return content
    }

    @PublishedApi
    @Trusted
    internal fun release(): Unit = lock.release()

    /** Closes the content if it is [AutoCloseable]. */
    @Trusted
    override fun close() {
        (content as? AutoCloseable)?.close()
        lock.dispose()
        reclaim(lock)
    }
}
