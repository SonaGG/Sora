package ownership

import gg.sona.sora.Owned

@Owned
abstract class Base(private val log: Handle) : AutoCloseable {
    abstract fun text(): String

    override fun close() = log.close()
}
