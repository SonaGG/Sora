package gg.sona.sora.lower.ownership

internal class MoveRules(private val walk: OwnershipWalk) {
    private val violations = walk.violations

    fun consume(content: Content, departure: Departure, site: Site, receiver: Cell? = null): Status {
        content.broken?.let { walk.access.use(content, Mode.SHARED, site) }
        if (content.loans.size > 1) {
            val notes = content.loans.map { "${it.describe()} was created" to it.cell.site }
            violations.report(site, "moves a value that can be ${content.loans.joinToString(" or ") { it.describe() }}", notes, "Move each of them in its own branch.")
        }
        return content.loans.map { consume(it, content, departure, site, receiver) }.reduce(Status::or)
    }

    private fun consume(loan: Loan, content: Content, departure: Departure, site: Site, receiver: Cell?): Status {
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
        cell.owner?.let { if (walk.isShut(cell)) walk.closings.refuse(it) else walk.closings.move(content, it) }
        leave(cell, Gone(departure, site, receiver))
        return Status(isLive = status.isLive || !status.isEmpty, isEmpty = status.isEmpty)
    }

    fun unite(content: Content, variable: Variable): Content {
        val state = walk.state ?: return content
        val cells = content.loans.map { it.cell }
        if (cells.size < 2 || !content.loans.all { it.isWhole && it.access == Mode.OWNED } || cells.any { it.name != null || it.parent != null }) return content
        val united = walk.cell(variable, null, variable.type, cells.first().site)
        state.cells[united] = cells.mapNotNull(state.cells::remove).reduceOrNull(Status::or) ?: return content
        for (hold in state.holds.filter { it.holder in cells }) state.holds.add(hold.copy(holder = united))
        state.holds.removeAll { it.holder in cells }
        return Content.of(Loan.whole(united))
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
        for (cell in state.cells.keys.filter { it.depth > depth && it.parent == null }.reversed()) {
            requireGone(state, cell, site, exit)
            if (cell.owner != null && state.cells[cell]?.isLive == true) close(cell, site)
            state.cells.remove(cell)
            cell.ending?.let { end(Loan.whole(cell), Broken(it, site)) }
            state.holds.removeAll { it.holder === cell }
        }
    }

    private fun close(cell: Cell, site: Site) {
        walk.access.requireFree(Loan.whole(cell), Mode.OWNED, site)
        end(Loan.whole(cell), Broken("was closed", site))
        cell.isClosed = true
    }

    fun requireGone(state: State, cell: Cell, site: Site, exit: String?) {
        val status = state.cells[cell] ?: return
        if (!status.isLive || cell.access != Mode.OWNED) return
        val gone = status.gone
        val isHidden = cell.site.isTrusted && !site.isTrusted
        val advice = when {
            gone != null -> "Close or move it on the other paths too."
            cell.name == null || isHidden -> "Keep it in a variable and close it, or call use { } on it."
            else -> "Call close(), wrap the code in use { }, or move it to another owner."
        }
        val subject = if (isHidden) "the ${cell.type.name.substringAfterLast('.')} created here" else cell.describe()
        val notes = listOfNotNull(cell.origin.takeUnless { isHidden }, gone?.let { it.departure.past to it.site }, exit?.let { it to site })
        val problem = if (gone == null) "never closes or moves $subject" else "closes or moves $subject only on some paths"
        val report = { violations.report(if (isHidden) cell.site.visible else cell.site, problem, notes, advice) }
        cell.owner?.let { walk.closings.require(it, isPartial = gone != null, report) } ?: report()
    }
}
