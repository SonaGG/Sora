package closing

import gg.sona.sora.*

class Holder(@Consumes part: Part) {
    val length = part.length

    init {
        val temporary = Part("temporary")
        println(temporary.length + part.length)
    }
}
