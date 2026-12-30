package gg.sona.sora

/**
 * Shares one value between several owners on any thread.
 *
 * Every [Arc] is closed once. The last one closes the content if it is [AutoCloseable]. Cloning and closing take one atomic
 * operation each and allocate nothing.
 *
 * ```kotlin
 * val shared = Arc(Texture(1))
 * val second = shared.clone()
 * draw(second.value)
 * second.close()
 * shared.close()
 * ```
 *
 * Two values that own each other through an [Arc] are never closed. Use a [Weak] for one direction.
 *
 * @param T The content. It is used by several threads, so it must be [Send] and [Sync].
 * @property value The content, as a borrow for reading.
 */
@Owned
@Send
@Sync
@Trusted
@Counted
public class Arc<@Send @Sync T : Any>(@Consumes public val value: T) : AutoCloseable {
    private val references = owning(ReferenceCount())

    /**
     * Adds an owner and returns its [Arc].
     *
     * @throws IllegalStateException if the last owner already closed the content.
     */
    public fun clone(): Arc<T> {
        references.add()
        return this
    }

    /** Creates a reference that does not keep the content open. */
    public fun downgrade(): Weak<T> = Weak(this)

    /**
     * Gives up this owner and returns the content if it was the last one, otherwise `null`.
     *
     * The returned content is not closed. It belongs to the caller.
     *
     * @throws IllegalStateException if the last owner already closed the content.
     */
    @Consumes
    @Owned
    public fun unwrap(): T? {
        if (!references.remove()) return null
        val content = value
        dispose()
        return content
    }

    /**
     * Removes this owner. The last one closes the content if it is [AutoCloseable].
     *
     * @throws IllegalStateException if the last owner already closed the content.
     */
    override fun close() {
        if (!references.remove()) return
        (value as? AutoCloseable)?.close()
        dispose()
    }

    private fun dispose() {
        references.dispose()
        reclaim(references)
        reclaim(this)
    }

    internal fun revive(): Boolean = references.addIfHeld()
}
