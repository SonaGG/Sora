package ownership.porting

import gg.sona.sora.Exclusive
import gg.sona.sora.Owned

@Owned
class Holder(private var current: Resource) : AutoCloseable {
    val name: String get() = current.name

    @Exclusive
    fun replace(next: Resource) {
        current.close()
        current = next
    }

    @Exclusive
    fun swap(next: Resource): Resource {
        val old = current
        current = next
        return old
    }

    @Exclusive
    fun cycle(count: Int) {
        for (index in 0..<count) {
            val old = current
            current = Resource("held$index")
            old.close()
        }
    }

    override fun close() = current.close()
}
