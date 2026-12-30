package gg.sona.sora.lower.ownership

internal class FunctionRules(private val function: CheckedFunction, private val violations: Violations, outer: State? = null) {
    private val walk = OwnershipWalk(function, violations, outer)

    private var isLeftEmpty = false
    private var isPassedOn = false

    val emptiesSelf: Boolean get() = isLeftEmpty && !isPassedOn

    fun check() {
        function.self?.let(::bindSelf)
        for ((variable, mode) in function.parameters) bind(variable, mode)
        val result = if (function.result == Mode.OWNED) Sink(walk, Cell("the result", function.resultType, function.site, Mode.OWNED), Departure.MOVED) else null
        val target = Frame.Target(function.label, 0, result) { content, site -> leave(content, site, result) }
        walk.frames.add(target)
        walk.depth = 1
        walk.evaluate(function.body)
        walk.depth = 0
        if (walk.state != null) {
            leave(Content.PLAIN, function.end, null)
            walk.moves.endScope(0, function.end, "left")
        }
    }

    private fun bind(variable: Variable, mode: Mode) {
        val state = checkNotNull(walk.state)
        if (!mode.isBorrow && mode != Mode.OWNED) return
        walk.depth = 1
        val cell = walk.cell(variable, variable.name, variable.type, variable.site, mode)
        cell.isParameter = true
        state.cells[cell] = if (mode == Mode.OWNED) Status(isLive = true, isEmpty = variable.type.isNullable) else Status.BORROWED
        state.contents[variable] = Content.of(Loan.whole(cell))
        cell.owner?.let { walk.closings.give(it, it, isOwned = true) }
    }

    private fun bindSelf(self: SelfFacts) {
        val state = checkNotNull(walk.state)
        val cell = Cell("this", self.type, function.site, self.role.mode)
        cell.depth = -1
        walk.self = cell
        self.constructed?.let { walk.closings.require(it) }
        state.cells[cell] = Status(isLive = self.role.mode == Mode.OWNED)
        for (variable in self.variables) state.contents[variable] = Content.of(Loan.whole(cell))
        if (self.role == SelfRole.READER) return
        for (field in self.fields) {
            val part = Cell(field.name, field.type, function.site, Mode.OWNED, cell)
            part.owner = field.owner
            cell.fields[field.name] = part
            state.cells[part] = if (self.role == SelfRole.CONSTRUCTOR) Status.EMPTY else Status(isLive = true, isEmpty = field.type.isNullable)
        }
        if (self.hasOwnedBase && self.role == SelfRole.CLOSER) {
            val base = Cell(CallRules.SUPER, self.type, function.site, Mode.OWNED, cell)
            cell.fields[CallRules.SUPER] = base
            state.cells[base] = Status(isLive = true)
        }
    }

    private fun leave(content: Content, site: Site, result: Sink?) {
        content.lambda?.let(walk.lambdas::escape)
        when {
            result != null -> if (!result.ownsContent) report(site, "returns a borrow of ${result.loans.first().describe()} as an owned value", "Annotate the function with @Borrowed, or return a value that it owns.")
            function.result.isBorrow -> content.loans.firstOrNull { !outlives(it) }?.let { report(site, "returns a borrow of ${it.describe()}, which ends with this function", "Return the owner instead.") }
            content.isTracked -> refuse(content, site)
        }
        function.self?.let { leaveSelf(it, site) }
    }

    private fun outlives(loan: Loan): Boolean {
        val owner = loan.cell.parent ?: loan.cell
        return owner === walk.self || loan.cell.access != Mode.OWNED
    }

    private fun refuse(content: Content, site: Site) {
        val loan = content.loans.first()
        if (loan.isWhole && loan.access == Mode.OWNED) {
            report(site, "returns ${loan.describe()}, but its result type ${function.resultType} is not @Owned", "Declare the owned class as the result, or annotate the function with @Owned.")
            walk.moves.forget(loan, site)
        } else {
            report(site, "returns a borrow of ${loan.describe()}", "Annotate the function with @Borrowed, so that callers know that the result ends with its owner.")
        }
    }

    private fun leaveSelf(self: SelfFacts, site: Site) {
        val state = checkNotNull(walk.state)
        val cell = checkNotNull(walk.self)
        when (self.role) {
            SelfRole.READER -> Unit
            SelfRole.WRITER, SelfRole.CONSTRUCTOR -> for (field in cell.fields.values) {
                val gone = state.cells[field]?.gone ?: continue
                violations.report(site, "leaves the field ${field.describe()} empty after it was ${gone.departure.past}", listOf(gone.departure.past to gone.site), "Store a new value in it, or annotate the function with @Consumes.")
            }
            SelfRole.CLOSER -> requireFieldsGone(state, cell, site)
            SelfRole.CONSUMER -> {
                val status = state.cells.getValue(cell)
                if (status.gone != null && !status.isLive) return run { isPassedOn = true }
                if (cell.fields.isNotEmpty() && status.gone == null) return requireFieldsGone(state, cell, site).also { isLeftEmpty = true }
                violations.report(site, "takes ownership of `this`, but does not close it on every path", advice = "Call close(), or pass `this` to a function that takes ownership.")
            }
        }
    }

    private fun requireFieldsGone(state: State, cell: Cell, site: Site) {
        for (field in cell.fields.values) {
            val status = state.cells.getValue(field)
            if (!status.isLive) continue
            val some = if (status.gone == null) "" else " on every path"
            val action = if (field.name == CallRules.SUPER) "call super.close()" else "close or move the field ${field.describe()}"
            violations.report(site, "does not $action$some", listOfNotNull(status.gone?.let { it.departure.past to it.site }), "Every owned part must be closed exactly once.")
        }
    }

    private fun report(site: Site, text: String, advice: String) = violations.report(site, text, advice = advice)
}
