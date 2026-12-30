package manual

import gg.sona.sora.Exclusive
import gg.sona.sora.Owned

@Owned
class Record(val id: Int) : AutoCloseable {
    private var name: String? = null
    private var total = 0L
    private var count = 0

    val isNew: Boolean get() = name == null && total == 0L && count == 0

    @Exclusive
    fun fill() {
        name = "record"
        total = -1
        count = id
    }

    override fun close() = Tally.add(if (isNew) 1 else 0)
}
