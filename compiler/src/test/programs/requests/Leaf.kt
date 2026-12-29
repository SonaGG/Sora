package requests

import gg.sona.sora.ForceInline

class Leaf(private val value: Int) : Node() {
    @ForceInline
    override fun weight() = value
}
