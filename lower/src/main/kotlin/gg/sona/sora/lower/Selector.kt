package gg.sona.sora.lower

import gg.sona.sora.mir.MirFunction

internal class Selector(val declaration: Declaration, val thunk: MirFunction, val index: Int, val signature: Signature) {
    val targets = LinkedHashMap<ClassInfo, Int>()
}
