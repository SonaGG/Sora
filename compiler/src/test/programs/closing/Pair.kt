package closing

import gg.sona.sora.*

@Owned
class Pair(@Consumes val first: Part, @Consumes val second: Part) : AutoCloseable {
    override fun close() {
        first.close()
        second.close()
    }
}
