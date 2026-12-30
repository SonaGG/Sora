package closing.manual

import gg.sona.sora.*

@Owned
class Item(private val counter: IntArray, val size: Int) : AutoCloseable {
    init {
        counter[0]++
    }

    override fun close() {
        counter[0]--
    }
}
