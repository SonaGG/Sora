package ownership

import gg.sona.sora.Consumes
import gg.sona.sora.Owned

@Owned
class Chain(val value: Int, private var next: Chain?) : AutoCloseable {
    fun sum(): Int = value + (next?.sum() ?: 0)

    @Consumes
    fun tail(): Chain? = next

    override fun close() {
        next?.close()
    }
}
