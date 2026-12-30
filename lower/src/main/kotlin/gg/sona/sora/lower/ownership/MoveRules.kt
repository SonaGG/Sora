package gg.sona.sora.lower.ownership

internal class MoveRules(private val walk: OwnershipWalk) {
    private val violations = walk.violations

    fun consume(content: Content, departure: Departure, site: Site): Status {
        content.broken?.let { walk.access.use(content, Mode.SHARED, site) }
        if (content.loans.size > 1) {
            val notes = content.loans.map { "${it.describe()} was created" to it.cell.site }
            violations.report(site, "moves a value that can be ${content.loans.joinToString(" or ") { it.describe() }}", notes, "Move each of them in its own branch.")
        }
        return content.loans.map { consume(it, departure, site) }.reduce(Status::or)
    }

    private fun consume(loan: Loan, departure: Departure, site: Site): Status {
        val state = checkNotNull(walk.state)
        val cell = loan.cell
        val status = state.cells[cell] ?: return Status(isLive = true)
        val gone = status.gone
        if (gone != null && gone.departure == Departure.CLOSED && departure == Departure.CLOSED) {
            val certainty = if (status.isLive || status.isEmpty) ", because some paths already closed it" else ""
            violations.report(site, "closes ${loan.describe()} twice$certainty", listOf("closed" to gone.site), "Close it once on every path.", key = "closed" to cell.site)
        } else {
            walk.access.requirePresent(loan, site)
        }
        walk.access.requireComplete(loan, site)
        walk.access.requireFree(loan, Mode.OWNED, site)
        for (recorder in walk.recorders) recorder.move(cell, site)
        leave(cell, Gone(departure, site))
        return Status(isLive = status.isLive || !status.isEmpty, isEmpty = status.isEmpty)
    }

    fun forget(loan: Loan, site: Site) = leave(loan.cell, Gone(Departure.MOVED, site))

    fun leave(cell: Cell, gone: Gone) {
        val state = checkNotNull(walk.state)
        for (part in cell.fields.values + cell) state.cells[part] = Status(gone = gone)
        end(Loan.whole(cell), Broken("was ${gone.departure.past}", gone.site))
        state.holds.removeAll { it.holder === cell }
    }

    fun end(loan: Loan, broken: Broken) = checkNotNull(walk.state).breakLoans(broken) { (!it.isWhole || it.cell.ending != null) && it.overlaps(loan) }

    fun promote(content: Content, depth: Int) {
        for (loan in content.loans) if (loan.cell.parent == null && loan.cell.access == Mode.OWNED && loan.cell.depth > depth) loan.cell.depth = depth
    }

    fun endScope(depth: Int, site: Site, exit: String? = null) {
        val state = walk.state ?: return
        for (cell in state.cells.keys.filter { it.depth > depth && it.parent == null }) {
            requireGone(state, cell, site, exit)
            state.cells.remove(cell)
            cell.ending?.let { end(Loan.whole(cell), Broken(it, site)) }
            state.holds.removeAll { it.holder === cell }
        }
    }

    fun requireGone(state: State, cell: Cell, site: Site, exit: String?) {
        val status = state.cells[cell] ?: return
        if (!status.isLive || cell.access != Mode.OWNED) return
        val gone = status.gone
        val advice = when {
            gone != null -> "Close or move it on the other paths too."
            cell.name == null -> "Keep it in a variable and close it, or call use { } on it."
            else -> "Call close(), wrap the code in use { }, or move it to another owner."
        }
        val notes = listOfNotNull(cell.origin, gone?.let { it.departure.past to it.site }, exit?.let { it to site })
        val problem = if (gone == null) "never closes or moves ${cell.describe()}" else "closes or moves ${cell.describe()} only on some paths"
        violations.report(cell.site, problem, notes, advice)
    }
}
