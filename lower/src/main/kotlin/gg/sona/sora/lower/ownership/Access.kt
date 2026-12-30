package gg.sona.sora.lower.ownership

internal class Access(val content: Content, val mode: Mode, val loans: List<Loan> = content.loans) {
    fun conflicts(other: Access): Loan? {
        if (mode == Mode.SHARED && other.mode == Mode.SHARED) return null
        return loans.firstOrNull { loan -> other.loans.any(loan::overlaps) }
    }

    fun isSameVariable(other: Access): Boolean =
        (mode != Mode.SHARED || other.mode != Mode.SHARED) && content.variable != null && content.variable === other.content.variable
}
