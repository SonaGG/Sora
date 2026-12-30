package gg.sona.sora

import gg.sona.sora.concurrent.Lock

@Owned
@Send
@Sync
public class Mutex<@Send T : Any> @Trusted constructor(@Consumes private val content: T) : AutoCloseable {
    private val lock = Lock()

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

    @Trusted
    override fun close() {
        (content as? AutoCloseable)?.close()
    }
}
