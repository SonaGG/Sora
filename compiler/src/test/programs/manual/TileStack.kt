package manual

import gg.sona.sora.Consumes
import gg.sona.sora.Exclusive
import gg.sona.sora.Owned

@Owned
class TileStack : AutoCloseable {
    private var first: Tile? = null
    var size = 0
        private set

    @Exclusive
    fun push(@Consumes tile: Tile) {
        val rest = first
        first = null
        tile.follow(rest)
        first = tile
        size++
    }

    @Exclusive
    fun pop(): Tile? {
        val top = first
        first = null
        if (top == null) return null
        first = top.detach()
        size--
        return top
    }

    override fun close() {
        first?.close()
    }
}
