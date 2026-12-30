package rejected.classes

import gg.sona.sora.Owned
import rejected.Handle

@Owned
class Box(var handle: Handle) : AutoCloseable {
    override fun close() = handle.close()
}
