package sharing

import gg.sona.sora.Arc
import gg.sona.sora.Trusted

@Trusted
class Unchecked(private val arc: Arc<Settings>) : AutoCloseable {
    override fun close() = arc.close()
}
