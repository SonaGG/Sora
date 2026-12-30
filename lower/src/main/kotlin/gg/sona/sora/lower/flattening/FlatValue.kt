package gg.sona.sora.lower.flattening

internal class FlatValue(val content: FlatContent, val leaves: IntArray, val presence: Int = ALWAYS) {
    companion object {
        const val ALWAYS = -1
    }
}
