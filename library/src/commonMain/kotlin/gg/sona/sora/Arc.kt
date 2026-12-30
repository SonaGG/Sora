package gg.sona.sora

@Owned
@Send
@Sync
@Trusted
public class Arc<@Send @Sync T : Any>(@Consumes public val value: T) : AutoCloseable {
    private val references = ReferenceCount()

    public fun clone(): Arc<T> {
        references.add()
        return this
    }

    public fun downgrade(): Weak<T> = Weak(this)

    @Consumes
    @Owned
    public fun unwrap(): T? = if (references.remove()) value else null

    override fun close() {
        if (references.remove()) (value as? AutoCloseable)?.close()
    }

    internal fun revive(): Boolean = references.addIfHeld()
}
