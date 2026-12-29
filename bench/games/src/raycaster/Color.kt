package gg.sona.sora.games.raycaster

import kotlin.jvm.JvmInline

@JvmInline
value class Color(val packed: Int) {
    constructor(red: Int, green: Int, blue: Int) : this(red shl 16 or (green shl 8) or blue)

    val red get() = packed shr 16 and 0xFF
    val green get() = packed shr 8 and 0xFF
    val blue get() = packed and 0xFF

    fun lit(light: Int) = Color(red * light shr 8, green * light shr 8, blue * light shr 8)

    fun mixed(other: Color, share: Int) = Color(
        mix(red, other.red, share),
        mix(green, other.green, share),
        mix(blue, other.blue, share),
    )

    private fun mix(first: Int, second: Int, share: Int) = (first * (256 - share) + second * share) shr 8
}
