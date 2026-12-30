package ownership.porting

import gg.sona.sora.Consumes
import gg.sona.sora.Exclusive
import gg.sona.sora.Owned

@Owned
class Resource(val name: String) : AutoCloseable {
    var hits = 0
        private set

    @Exclusive
    fun hit(): Int = ++hits

    @Consumes
    fun intoName(): String {
        val result = name
        close()
        return result
    }

    override fun close() = println("close $name $hits")

    companion object {
        fun load(name: String?): Resource? = if (name.isNullOrEmpty()) null else Resource(name)

        fun parse(text: String): Resource {
            require(text.isNotBlank()) { "blank" }
            return Resource(text.trim())
        }
    }
}
