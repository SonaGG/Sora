package ownership

import gg.sona.sora.Consumes
import gg.sona.sora.Owned
import gg.sona.sora.Trusted

@Owned
@Trusted
class Slot<T : AutoCloseable>(@Consumes val value: T) : AutoCloseable {
    override fun close() = value.close()
}
