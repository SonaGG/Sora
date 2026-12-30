package gg.sona.sora.lower.flattening

internal class FlatSignatures {
    private val origins = HashMap<Int, List<Int>>()

    fun add(function: Int, positions: List<Int>) {
        origins[function] = positions
    }

    fun originOf(function: Int, position: Int): Int = origins[function]?.get(position) ?: position

    companion object {
        const val NONE = FunctionFlattener.NO_ORIGIN
    }
}
