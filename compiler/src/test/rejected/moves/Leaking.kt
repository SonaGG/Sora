package rejected.moves

import gg.sona.sora.Owned
import rejected.Handle

@Owned
class Leaking(private val handle: Handle) : AutoCloseable {
    override fun close() = Unit
}
