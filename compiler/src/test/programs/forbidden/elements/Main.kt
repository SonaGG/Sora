package forbidden.elements

import gg.sona.sora.NativeBuffer

fun main() = NativeBuffer(2) { "text $it" }.use { println(it.size) }
