package sharing

import gg.sona.sora.Owned
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch

@OptIn(ExperimentalAtomicApi::class)
@Owned
class Texture(val id: Int, private val closed: AtomicInt) : AutoCloseable {
    val area: Int get() = id * id

    override fun close() {
        closed.incrementAndFetch()
    }
}
