package gg.sona.sora.lower.ownership

internal class AccessRules(private val walk: OwnershipWalk) {
    private val violations = walk.violations

    fun use(content: Content, access: Mode, site: Site) {
        val broken = content.broken
        if (broken == null) return content.loans.forEach { use(it, access, site) }
        val loan = content.loans.first()
        violations.report(site, "uses ${if (loan.isWhole) "" else "a borrow of "}${loan.describe()} after it ${broken.text}", listOf("${broken.text.removePrefix("was ")}" to broken.site), "Read what is needed again, or finish with the borrow first.")
    }

    fun use(loan: Loan, access: Mode, site: Site) {
        requirePresent(loan, site)
        requireComplete(loan, site)
        requireFree(loan, access, site)
        if (access == Mode.EXCLUSIVE && loan.access == Mode.SHARED) {
            val advice = if (loan.cell.name == "this") "Annotate the function with @Exclusive." else "Annotate the parameter with @Exclusive, or keep shared values that change in a Mutex."
            violations.report(site, "changes ${loan.describe()}, which it only borrows for reading", listOf(loan.cell.origin), advice)
        }
        for (recorder in walk.recorders) recorder.note(loan, access, site)
        if (!loan.isWhole) return
        val broken = Broken(if (access == Mode.EXCLUSIVE) "was changed" else "was read", site)
        checkNotNull(walk.state).breakLoans(broken) { !it.isWhole && it.overlaps(loan) && (access == Mode.EXCLUSIVE || it.access == Mode.EXCLUSIVE) }
    }

    fun requirePresent(loan: Loan, site: Site): Boolean {
        var isPresent = true
        val state = checkNotNull(walk.state)
        val ending = loan.cell.ending
        if (ending != null && loan.cell !in state.cells) {
            violations.report(site, "uses ${loan.describe()} after it $ending", listOf("borrowed" to loan.cell.site), "Finish with it inside of the lambda, or copy what is needed.")
            isPresent = false
        }
        if (loan.cell.isClosed && loan.cell !in state.cells) {
            violations.report(site, "uses ${loan.describe()} after the end of its block, where it was closed", listOf("created" to loan.cell.site), "Move the variable out of the block, or copy what is needed.")
            isPresent = false
        }
        for (cell in listOfNotNull(loan.cell, loan.cell.parent)) {
            val status = state.cells[cell] ?: continue
            val gone = status.gone ?: continue
            isPresent = false
            if (gone.departure == Departure.SUSPENDED) {
                violations.report(site, "keeps a borrow of ${loan.describe()} while it is suspended", listOf("suspended" to gone.site), "Finish with the borrow before the suspending call, or take ownership.")
                continue
            }
            val certainty = if (status.isLive || status.isEmpty) " on some paths" else ""
            val advice = if (certainty.isEmpty()) "Use it before, or give the variable a new value." else "Do the same on every path, or use it before."
            violations.report(site, "uses ${loan.describe()} after it was ${gone.departure.past}$certainty", listOf(gone.departure.past to gone.site), advice, key = "used" to cell.site)
        }
        return isPresent
    }

    fun requireComplete(loan: Loan, site: Site) {
        if (!loan.isWhole || loan.cell.fields.isEmpty()) return
        val state = checkNotNull(walk.state)
        for (field in loan.cell.fields.values) {
            val gone = state.cells[field]?.gone ?: continue
            violations.report(site, "uses ${loan.describe()} after its field ${field.describe()} was ${gone.departure.past}", listOf(gone.departure.past to gone.site), "Use it before the field is taken out.")
        }
    }

    fun requireFree(loan: Loan, access: Mode, site: Site) {
        for (hold in checkNotNull(walk.state).holds) {
            if (!hold.loan.overlaps(loan) || access == Mode.SHARED && hold.loan.access == Mode.SHARED) continue
            val action = if (hold.loan.access == Mode.SHARED) "reads" else "changes"
            violations.report(site, "uses ${loan.describe()} while ${hold.user.text} still $action it", listOf("used by ${hold.user.text}" to hold.site), hold.user.advice)
        }
    }
}
