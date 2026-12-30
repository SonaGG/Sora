package manual

import gg.sona.sora.Consumes
import gg.sona.sora.Exclusive
import gg.sona.sora.Owned

@Owned
class Tile(val id: Int) : AutoCloseable {
    private var next: Tile? = null

    @Exclusive
    fun follow(@Consumes tile: Tile?) {
        val old = next
        next = tile
        old?.close()
    }

    @Exclusive
    fun detach(): Tile? {
        val rest = next
        next = null
        return rest
    }

    override fun close() {
        Tally.add(id)
        next?.close()
    }
}
