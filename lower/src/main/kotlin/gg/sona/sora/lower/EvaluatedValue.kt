package gg.sona.sora.lower

internal class EvaluatedValue(val bits: Long, val target: EvaluatedObject? = null, val function: Int = NONE, val parts: List<EvaluatedValue> = emptyList()) {
    val isNumber: Boolean get() = target == null && function == NONE && parts.isEmpty()

    val isNull: Boolean get() = isNumber && bits == 0L

    fun moved(distance: Long): EvaluatedValue = EvaluatedValue(bits + distance, target, function)

    companion object {
        const val NONE = -1
        val ZERO = EvaluatedValue(0)
        val ONE = EvaluatedValue(1)

        fun of(value: Boolean): EvaluatedValue = if (value) ONE else ZERO
    }
}
