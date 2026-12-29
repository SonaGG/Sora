package requests

import gg.sona.sora.ForceInline

abstract class Node {
    @ForceInline
    abstract fun weight(): Int
}
