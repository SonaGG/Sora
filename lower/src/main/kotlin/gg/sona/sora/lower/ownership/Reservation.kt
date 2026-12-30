package gg.sona.sora.lower.ownership

internal class Reservation(val site: Site, val name: String, private val variables: List<Variable>, private val loans: List<Loan>) {
    fun covers(variable: Variable, content: Content): Boolean = variable in variables || content.loans.any { loan -> loans.any(loan::overlaps) }
}
