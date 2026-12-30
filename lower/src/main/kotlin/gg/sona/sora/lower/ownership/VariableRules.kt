package gg.sona.sora.lower.ownership

internal class VariableRules(private val walk: OwnershipWalk) {
    private val violations = walk.violations
    private val aliases = HashMap<Variable, Variable>()
    private val reservations = ArrayList<Reservation>()

    fun read(step: Step.Read): Content {
        val state = checkNotNull(walk.state)
        val variable = step.variable
        val content = state.contents[variable] ?: outer(variable, step.site)
        walk.closings.read(step)
        if (!step.site.isTrusted) reservations.firstOrNull { it.covers(root(variable), content) }?.let { violations.reportTwice(it.site, content, root(variable), it.name) }
        return content.copy(variable = variable, read = if (step.spot == null) content.read else step)
    }

    private fun root(variable: Variable): Variable = aliases[variable] ?: variable

    fun reserve(step: Step.Reserved, sink: Sink?): Content {
        val loans = step.variables.flatMap { walk.state?.contents?.get(it)?.loans.orEmpty() }
        reservations += Reservation(step.site, step.name, step.variables.map(::root), loans)
        return walk.evaluate(step.body, sink).also { reservations.removeLast() }
    }

    private fun outer(variable: Variable, site: Site): Content {
        val content = walk.outerContent(variable) ?: return Content.PLAIN
        if (content.isTracked) walk.lambdas.refuseCapture(content, variable, site)
        return Content(lambda = content.lambda)
    }

    fun declare(step: Step.Declare): Content {
        val variable = step.variable
        val value = step.value
        if (!step.moves) {
            if (value is Step.Read) aliases[variable] = root(value.variable)
            val content = value?.let(walk::evaluate) ?: Content.PLAIN
            walk.state?.contents?.put(variable, walk.moves.unite(content, variable).copy(variable = null))
            return Content.PLAIN
        }
        if (value is Step.Lambda && !variable.isMutable) {
            checkNotNull(walk.state).contents[variable] = walk.evaluate(value)
            return Content.PLAIN
        }
        val cell = walk.cell(variable, variable.name, variable.type, variable.site)
        val sink = Sink(walk, cell, Departure.MOVED)
        if (value == null) walk.state?.cells?.put(cell, Status.EMPTY) else walk.evaluate(value, sink)
        val state = walk.state ?: return Content.PLAIN
        val content = sink.content(step.site)
        state.contents[variable] = content
        variable.owner?.let {
            if (sink.isMixed) walk.closings.refuse(it)
            walk.closings.give(it, it, isOwned = value != null && !sink.isTaken && content.loans.singleOrNull()?.cell === cell)
        }
        return Content.PLAIN
    }

    fun assign(step: Step.Assign): Content {
        val variable = step.variable
        val temporary = walk.cell(step, variable.name, variable.type, step.site)
        val sink = Sink(walk, temporary, Departure.MOVED)
        walk.evaluate(step.value, sink)
        val state = walk.state ?: return Content.PLAIN
        val content = sink.content(step.site)
        val value = state.cells.remove(temporary)
        val current = state.contents[variable] ?: walk.outerContent(variable)
        if (current == null && !content.isTracked) return Content.PLAIN
        val owner = current?.loans?.singleOrNull { it.isWhole && it.access == Mode.OWNED }?.cell
        if (owner != null) replace(owner, step.site)
        if (content.isTracked && walk.outerContent(variable) != null) walk.refuseKeeping(content, step.site, "the captured variable `${variable.name}`")
        val isOwned = content.loans.singleOrNull()?.cell === temporary
        give(step, owner, isOwned)
        if (!isOwned) {
            if (owner != null) state.cells[owner] = Status.EMPTY
            state.contents[variable] = if (content.isTracked || owner == null) content else Content.of(Loan.whole(owner))
            return Content.PLAIN
        }
        val cell = owner ?: walk.cell(variable, variable.name, variable.type, variable.site)
        state.cells[cell] = checkNotNull(value)
        state.contents[variable] = Content.of(Loan.whole(cell))
        return Content.PLAIN
    }

    private fun give(step: Step.Assign, cell: Cell?, isOwned: Boolean) {
        val owner = step.variable.owner ?: return
        val isOutside = walk.barriers.isNotEmpty() && (cell == null || walk.isShut(cell))
        if (step.spot == null || isOutside) walk.closings.refuse(owner) else walk.closings.give(step.spot, owner, isOwned)
    }

    private fun replace(owner: Cell, site: Site) {
        val state = checkNotNull(walk.state)
        val status = state.cells[owner] ?: return
        if (status.isLive) {
            val notes = listOfNotNull(owner.origin, status.gone?.let { "${it.departure.past} on another path" to it.site })
            val report = { violations.report(site, "assigns a new value to ${owner.describe()}, which still owns its old one", notes, "Close or move the old value first.") }
            owner.owner?.let { walk.closings.require(it, isPartial = status.gone != null, report) } ?: report()
            walk.access.requireFree(Loan.whole(owner), Mode.OWNED, site)
        }
        walk.moves.end(Loan.whole(owner), Broken("was replaced", site))
        for (recorder in walk.recorders) recorder.note(Loan.whole(owner), Mode.EXCLUSIVE, site)
    }
}
