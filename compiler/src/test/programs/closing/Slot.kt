package closing

import gg.sona.sora.*

@Owned
class Slot(@Consumes part: Part) : AutoCloseable {
    private var part = part

    @Exclusive
    fun replace(name: String, isFailing: Boolean) {
        val old = part
        part = Part(if (isFailing) "$name ${fail("replaces $name")}" else name)
        println("replaced ${old.name}")
    }

    @Exclusive
    fun overwrite(name: String) {
        part = Part(name)
        println("stored ${part.name}")
    }

    override fun close() {
        println("close slot")
        part.close()
    }
}
