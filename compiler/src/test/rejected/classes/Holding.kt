package rejected.classes

import gg.sona.sora.Consumes
import gg.sona.sora.Exclusive
import gg.sona.sora.Owned
import rejected.Handle

@Owned
class Holding(private var first: Handle, private val second: Handle) : AutoCloseable {
    fun changesField() = first.write()

    fun takesField(): Handle = first

    @Exclusive
    fun leavesEmpty(): Handle = first

    @Exclusive
    fun overwrites(next: Handle, isClosed: Boolean) {
        if (isClosed) first.close()
        first = next
    }

    @Exclusive
    fun callsWhileEmpty(next: Handle) {
        first.close()
        println("a")
        first = next
    }

    @Consumes
    fun forgetsSecond(): Handle = first

    @Consumes
    fun forgetsItself() = println(first.name)

    override fun close() {
        first.close()
    }
}
