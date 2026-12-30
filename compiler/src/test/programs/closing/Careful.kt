package closing

import gg.sona.sora.*

@Owned
class Careful(@Consumes val part: Part) : AutoCloseable {
    init {
        try {
            fail("careful")
        } catch (failure: Broken) {
            part.close()
            throw failure
        }
    }

    override fun close() = part.close()
}
