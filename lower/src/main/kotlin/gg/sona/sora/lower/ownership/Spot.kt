package gg.sona.sora.lower.ownership

internal data class Spot(val file: Any, val symbol: Int, val offset: Int = DECLARATION) {
    private companion object {
        const val DECLARATION = -2
    }
}
