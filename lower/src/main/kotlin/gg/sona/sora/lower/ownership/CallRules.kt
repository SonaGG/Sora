package gg.sona.sora.lower.ownership

internal class CallRules(private val walk: OwnershipWalk) {
    private val violations = walk.violations

    fun call(step: Step.Call): Content {
        if (step.isSuper) return superCall(step)
        val taken = ArrayList<Cell>()
        val lambdas = ArrayList<Pair<Step.Lambda, Demand>>()
        step.arguments.forEachIndexed { index, argument ->
            if (argument == null) return@forEachIndexed
            val demand = demand(step, index)
            if (demand.mode == Mode.OWNED) taken += take(step, demand, argument, index) else {
                val content = walk.evaluate(argument)
                if (walk.state == null) return Content.PLAIN
                val lambda = content.lambda
                if (lambda != null) if (demand.lambda == null) walk.lambdas.escape(lambda) else lambdas += lambda to demand
                walk.state?.contents?.put(step.slots[index], content)
            }
            if (walk.state == null) return Content.PLAIN
        }
        val accesses = step.arguments.indices.mapNotNull { access(step, it) }
        if (requireDistinct(step.contract.name, step.site, accesses)) for (access in accesses) walk.access.use(access.content, access.mode, step.site)
        for ((lambda, demand) in lambdas) {
            val used = walk.lambdas.run(lambda, demand, accesses.firstOrNull()?.content, step.site)
            if (demand.lambda != LambdaUse.SENT) requireDistinct(step.contract.name, step.site, accesses, used)
        }
        for (cell in taken) walk.state?.cells?.remove(cell)
        walk.interrupt(step.site)
        if (step.contract.isSuspending) suspend(step.site)
        if (step.contract.neverReturns) {
            walk.leaveByThrowing(step.site, setOf("kotlin/Throwable"))
            return Content.PLAIN
        }
        return result(step, accesses)
    }

    private fun demand(step: Step.Call, index: Int): Demand = step.contract.demands.getOrNull(index) ?: Demand("argument $index", Mode.ORDINARY)

    private fun superCall(step: Step.Call): Content {
        val self = walk.self
        val base = self?.fields?.get(SUPER)
        if (base != null && step.contract.isClosing) {
            walk.moves.consume(Content.of(Loan.whole(base)), Departure.CLOSED, step.site)
            walk.interrupt(step.site)
            return Content.PLAIN
        }
        for (argument in step.arguments.drop(1)) if (argument != null) walk.evaluate(argument).let { if (it.isTracked) refuse(step, it, argument.site, "its superclass") }
        if (self != null && walk.state != null) walk.access.use(Loan.whole(self), step.contract.demands.first().mode, step.site)
        if (walk.state != null) walk.interrupt(step.site)
        return Content.PLAIN
    }

    private fun take(step: Step.Call, demand: Demand, argument: Step, index: Int): Cell {
        val isClosing = step.contract.isClosing
        val slot = step.slots[index]
        val cell = walk.cell(slot, null, slot.type, argument.site)
        val sink = Sink(walk, cell, if (isClosing) Departure.CLOSED else Departure.MOVED, step.site.takeIf { isClosing })
        walk.evaluate(argument, sink)
        if (sink.isTaken) cell.owner?.let(walk.closings::refuse)
        val isExposed = argument is Step.Read && step.arguments.drop(index + 1).any { canThrow(it) }
        if (isExposed) sink.owner?.let { walk.closings.require(it) }
        if (walk.state == null || sink.ownsContent) return cell.also { if (!isClosing) sink.variable?.let { forsake(it, argument.site) } }
        val loan = sink.loans.first()
        val notes = listOf(loan.cell.origin)
        if (isClosing) violations.report(step.site, "closes ${loan.describe()}, which it only borrows", notes, "Leave closing to the owner, or take ownership of it.")
        else violations.report(argument.site, "passes a borrow of ${loan.describe()} to ${step.contract.name}, which takes ownership of `${demand.name}`", notes, "Pass a value that this function owns, or annotate `${demand.name}` with @Borrowed.")
        return cell
    }

    private fun canThrow(step: Step?): Boolean = when (step) {
        null, is Step.Read, is Step.Null, is Step.Truth, is Step.Lambda -> false
        is Step.Plain -> step.canThrow || step.parts.any(::canThrow)
        else -> true
    }

    private fun forsake(variable: Variable, site: Site) {
        if (variable.type.isCopied || variable.type.ownership != Ownership.NONE) return
        val cell = walk.cell(variable, variable.name, variable.type, variable.site)
        checkNotNull(walk.state).contents[variable] = Content(listOf(Loan.whole(cell)), broken = Broken("was moved", site), variable = variable)
    }

    private fun access(step: Step.Call, index: Int): Access? {
        val state = walk.state ?: return null
        val demand = demand(step, index)
        val content = state.contents.remove(step.slots[index]) ?: return null
        val site = checkNotNull(step.arguments[index]).site
        if (demand.lambda != null && demand.lambda != LambdaUse.DURING_CALL && content.lambda == null) {
            violations.report(site, "runs a function value in other threads, whose captured values are unknown", advice = "Pass a lambda directly to ${step.contract.name}.")
        }
        if (demand.lambda != null && demand.received == Mode.SHARED && content.variable?.received == Mode.EXCLUSIVE) {
            violations.report(site, "passes `${content.variable.name}`, which may change what it receives, to ${step.contract.name}, which only lends for reading", advice = "Annotate the parameter of ${step.contract.name} with @Exclusive, or `${content.variable.name}` with @Borrowed.")
        }
        if (walk.threads > 0 && !step.contract.isReading && content.loans.any { it.type.isReadableArray }) return changeArray(step, content, site)
        when (demand.mode) {
            Mode.ORDINARY -> if (content.isTracked) refuse(step, content, site, "`${demand.name}`")
            Mode.RECEIVER -> {
                val isOrdinary = content.loans.all { it.type.ownership == Ownership.NONE }
                if (isOrdinary || step.contract.isHarmless) return Access(content, Mode.SHARED)
                refuse(step, content, site, "its receiver")
            }
            Mode.SHARED, Mode.EXCLUSIVE -> return Access(content, demand.mode)
            Mode.OWNED -> Unit
        }
        return null
    }

    private fun changeArray(step: Step.Call, content: Content, site: Site): Access? {
        val loan = content.loans.firstOrNull { it.access == Mode.SHARED } ?: return Access(content, Mode.EXCLUSIVE)
        violations.report(site, "passes ${loan.describe()} to ${step.contract.name} in another thread, which could change it", listOf(loan.cell.origin), "Only read its elements here, or use parallelFill, a slice or a Mutex to change them.")
        return null
    }

    private fun refuse(step: Step.Call, content: Content, site: Site, target: String) {
        if (content.broken != null) return walk.access.use(content, Mode.SHARED, site)
        val loan = content.loans.first()
        val advice = "Annotate the parameter with @Borrowed when the function only uses it, or with @Consumes when it becomes the owner."
        if (loan.isWhole && loan.access == Mode.OWNED) walk.moves.forget(loan, site)
        violations.report(site, "passes ${loan.describe()} to ${step.contract.name} as $target, which could keep it", listOf(loan.cell.origin), advice)
    }

    fun requireDistinct(name: String, site: Site, accesses: List<Access>, others: List<Access>? = null): Boolean {
        var isDistinct = true
        for ((index, access) in accesses.withIndex()) for (other in others ?: accesses.drop(index + 1)) {
            val loan = access.conflicts(other)
            if (loan == null && !access.isSameVariable(other)) continue
            violations.reportTwice(site, Content(listOfNotNull(loan)), access.content.variable, name)
            isDistinct = false
        }
        return isDistinct
    }

    private fun suspend(site: Site) {
        val state = checkNotNull(walk.state)
        val gone = Gone(Departure.SUSPENDED, site)
        for (cell in state.cells.keys.toList()) if (cell.access.isBorrow) state.change(cell) { it.copy(gone = gone) }
        state.breakLoans(Broken("was suspended", site)) { !it.isWhole && it.cell in state.cells }
    }

    private fun result(step: Step.Call, accesses: List<Access>): Content {
        val contract = step.contract
        val isOrdinary = step.type.ownership == Ownership.NONE
        return when {
            contract.isGuard -> guard(step, accesses)
            isOrdinary && contract.isGeneric && contract.result != Mode.ORDINARY -> Content.PLAIN
            contract.result == Mode.OWNED -> created(step)
            contract.result == Mode.ORDINARY && !isOrdinary -> refuseResult(contract, step.type, step.site)
            step.type.isCopied || contract.isCopying && step.type.sendObstacle == null -> Content.PLAIN
            contract.result == Mode.ORDINARY -> {
                val isReceiver = contract.demands.firstOrNull()?.mode == Mode.RECEIVER
                Content(if (isReceiver) accesses.firstOrNull()?.loans.orEmpty().map { result(step, it, Mode.EXCLUSIVE) } else emptyList())
            }
            else -> {
                val loans = accesses.flatMap { access -> access.loans.map { result(step, it, access.mode) } }
                Content(loans.ifEmpty { listOf(walk.static(contract.name, step.type, step.site)) })
            }
        }
    }

    private fun refuseResult(contract: Contract, type: ValueType, site: Site): Content {
        violations.report(site, "gets $type from ${contract.name}, which does not say who owns it", advice = "Annotate the function with @Owned when the caller becomes the owner, or with @Borrowed.")
        return Content.PLAIN
    }

    fun receive(step: Step.Received): Content {
        val content = walk.evaluate(step.value)
        if (walk.state == null || content.isTracked || content.isNull) return content
        return refuseResult(step.contract, step.type, step.site)
    }

    private fun created(step: Step.Call): Content {
        val cell = walk.cell(step, null, step.type, step.site)
        checkNotNull(walk.state).cells[cell] = Status(isLive = true, isEmpty = step.type.isNullable)
        return Content.of(Loan.whole(cell))
    }

    private fun guard(step: Step.Call, accesses: List<Access>): Content {
        val state = checkNotNull(walk.state)
        val cell = walk.cell(step, null, step.type, step.site, Mode.EXCLUSIVE)
        cell.ending = "was unlocked"
        cell.description = "the locked value"
        state.cells[cell] = Status.BORROWED
        for (loan in accesses.flatMap { it.loans }) state.holds.add(Hold(cell, loan.copy(access = Mode.SHARED), step.site, Holder.LOCK))
        return Content.of(Loan.whole(cell))
    }

    private fun result(step: Step.Call, loan: Loan, mode: Mode): Loan {
        val isWritable = step.contract.result != Mode.SHARED && loan.access != Mode.SHARED
        return loan.copy(access = if (isWritable && mode == Mode.EXCLUSIVE) Mode.EXCLUSIVE else Mode.SHARED, isWhole = false, type = step.type)
    }

    fun agree(step: Step.Agree): Content {
        val state = checkNotNull(walk.state)
        val accesses = step.demands.mapNotNull { (variable, demand) ->
            val content = state.contents[variable]
            if (content == null || !demand.mode.isBorrow || content.lambda != null) return@mapNotNull null
            Access(content, demand.mode)
        }
        if (requireDistinct(step.name, step.site, accesses)) for (access in accesses) walk.access.use(access.content, access.mode, step.site)
        return Content.PLAIN
    }

    fun require(step: Step.Require): Content {
        val obstacle = (if (step.isSent) step.type.sendObstacle else step.type.shareObstacle) ?: return Content.PLAIN
        val action = if (step.isSent) "sent to another thread" else "shared between threads"
        violations.report(step.site, "uses ${step.type} for `${step.name}`, which must be safe to be $action, but $obstacle", advice = "Use a type that is @${if (step.isSent) "Send" else "Sync"}.")
        return Content.PLAIN
    }

    companion object {
        const val SUPER = "super"
    }
}
