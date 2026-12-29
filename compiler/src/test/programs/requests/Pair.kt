package requests

import gg.sona.sora.ForceInline

class Pair(private val left: Node, private val right: Node) : Node() {
    @ForceInline
    override fun weight(): Int = left.weight() * 3 + right.weight()
}
