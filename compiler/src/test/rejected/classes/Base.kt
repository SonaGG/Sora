package rejected.classes

import gg.sona.sora.Owned
import rejected.Handle

@Owned
open class Base(private val handle: Handle) : AutoCloseable {
    override fun close() = handle.close()
}
