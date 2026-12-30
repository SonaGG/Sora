package gg.sona.sora

/**
 * Refers to the content of an [Arc] without keeping it open.
 *
 * The memory of the content is only freed when no [Weak] refers to it any more.
 *
 * @see Arc.downgrade
 */
@Send
@Sync
@Trusted
public class Weak<@Send @Sync T : Any> internal constructor(private val arc: Arc<T>) {
    /** Returns a new owner of the content, or `null` if the content was closed. */
    @Owned
    public fun upgrade(): Arc<T>? = if (arc.revive()) arc else null
}
