package rejected.tricky

import gg.sona.sora.Owned
import rejected.Handle

@Owned
data class Copied(val first: Handle, val second: Handle) : AutoCloseable {
    override fun close() {
        first.close()
        second.close()
    }
}
