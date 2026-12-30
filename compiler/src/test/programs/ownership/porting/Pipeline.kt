package ownership.porting

import gg.sona.sora.Owned

@Owned
class Pipeline(private val first: Resource, private val second: Resource?) : AutoCloseable {
    fun describe(): String = "${first.name} ${second?.name}"

    override fun close() {
        second?.close()
        first.close()
    }
}
