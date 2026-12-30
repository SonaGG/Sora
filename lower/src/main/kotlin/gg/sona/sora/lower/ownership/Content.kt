package gg.sona.sora.lower.ownership

internal data class Content(
    val loans: List<Loan> = emptyList(),
    val lambda: Step.Lambda? = null,
    val isNull: Boolean = false,
    val broken: Broken? = null,
    val variable: Variable? = null,
    val read: Step.Read? = null,
) {
    val isTracked: Boolean get() = loans.isNotEmpty()

    infix fun or(other: Content): Content = when {
        this == other || other === PLAIN && isTracked -> this
        this === PLAIN && other.isTracked -> other
        else -> Content((loans + other.loans).distinct(), lambda ?: other.lambda, isNull && other.isNull, broken ?: other.broken)
    }

    companion object {
        val PLAIN = Content()
        val NULL = Content(isNull = true)

        fun of(loan: Loan): Content = Content(listOf(loan))
    }
}
