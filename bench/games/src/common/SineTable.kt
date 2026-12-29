package gg.sona.sora.games.common

import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

object SineTable {
    const val STEPS = 4096
    private const val PRECISION = 1_000_000.0
    private val values = FloatArray(STEPS) { ((sin(it * 2 * PI / STEPS) * PRECISION).roundToInt() / PRECISION).toFloat() }

    fun sine(step: Int) = values[step and STEPS - 1]

    fun cosine(step: Int) = values[step + STEPS / 4 and STEPS - 1]
}
