package gg.sona.sora.lower

internal class CaptureUses {
    val values = LinkedHashMap<Int, Representation>()
    val declared = HashSet<Int>()
    val callees = LinkedHashSet<Declaration>()
}
