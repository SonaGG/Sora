package closing

import gg.sona.sora.*

@Owned
class Part(val name: String) : AutoCloseable {
    val length: Int get() = name.length

    @Consumes
    fun finish(): Int {
        val result = length
        close()
        return result
    }

    override fun close() = println("close $name")
}
