package gg.sona.sora

@Send
@Sync
@Trusted
public class Weak<@Send @Sync T : Any> internal constructor(private val arc: Arc<T>) {
    @Owned
    public fun upgrade(): Arc<T>? = if (arc.revive()) arc else null
}
