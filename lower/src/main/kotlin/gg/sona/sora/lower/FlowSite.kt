package gg.sona.sora.lower

internal abstract class FlowSite(val subject: Int) {
    private var seen = IntArray(2) { UNSEEN }
    private var count = 0

    var isOpen = false
    var acceptsNull = false

    fun accept(type: Int): Boolean {
        for (index in 0..<count) if (seen[index] == type) return false
        if (count == seen.size) seen = seen.copyOf(count * 2)
        seen[count++] = type
        return true
    }

    private companion object {
        const val UNSEEN = -1
    }
}
