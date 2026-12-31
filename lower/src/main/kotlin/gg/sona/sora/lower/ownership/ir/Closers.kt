package gg.sona.sora.lower.ownership.ir

import gg.sona.sora.lower.ownership.Spot

internal class Closers {
    val owners = HashMap<Spot, Closer>()
    val fields = HashMap<Spot, Closer>()
}
