package gg.sona.sora.lower

internal class CallSite(val selector: Selector, val arguments: IntArray, val result: Int) {
    private var seen = TypeSet.EMPTY

    var isOpen = false

    fun accept(type: Int): Boolean {
        val merged = seen + TypeSet.of(type)
        if (merged === seen) return false
        seen = merged
        return true
    }
}
