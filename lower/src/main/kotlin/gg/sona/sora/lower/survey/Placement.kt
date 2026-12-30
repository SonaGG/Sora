package gg.sona.sora.lower.survey

internal class Placement(val isConfined: Boolean, val isReturned: Boolean, val isCarried: Boolean, val outcomes: Int) {
    companion object {
        const val BOUNDED = 1
        const val ACCUMULATING = 2
        const val ESCAPING = 4
    }
}
