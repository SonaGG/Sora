package gg.sona.sora.lower.ownership

internal class LambdaRules(private val walk: OwnershipWalk) {
    private val violations = walk.violations

    fun invoke(step: Step.Invoke, sink: Sink?): Content {
        val function = walk.evaluate(step.function)
        val lambda = function.lambda
        if (walk.state == null) return Content.PLAIN
        if (lambda == null) {
            walk.access.use(function, Mode.SHARED, step.site)
            val received = function.variable?.received
            val accesses = ArrayList<Access>()
            for (argument in step.arguments) {
                val content = walk.evaluate(argument)
                if (walk.state == null) return Content.PLAIN
                content.lambda?.let(::escape)
                if (content.isTracked && received != null) accesses += Access(content, received)
                else if (content.isTracked) refuseValue(argument.site, "passes ${content.loans.first().describe()} to a function value")
            }
            if (walk.calls.requireDistinct("a function value", step.site, accesses)) for (access in accesses) walk.access.use(access.content, access.mode, step.site)
            walk.interrupt(step.site)
            sink?.accept(Content.PLAIN, step.site)
            return Content.PLAIN
        }
        val arguments = lambda.bound + step.arguments
        lambda.parameters.forEachIndexed { index, parameter ->
            val content = arguments.getOrNull(index)?.let(walk::evaluate) ?: Content.PLAIN
            walk.state?.contents?.put(parameter, content.copy(variable = null))
        }
        if (walk.state == null) return Content.PLAIN
        val isStored = step.function is Step.Read && step.function.spot != null
        if (!isStored) return walk.labeled(lambda.label, lambda.body, step.site, sink)
        return walk.shut(walk.state?.cells?.keys.orEmpty()) { walk.labeled(lambda.label, lambda.body, step.site, sink) }
    }

    private fun refuseValue(site: Site, text: String) =
        violations.report(site, "$text, and nothing says whether that function keeps it", advice = "Annotate the lambda parameter with @Borrowed, make the function that takes it inline, or use a class with @Owned or an interface with annotated parameters.")

    fun escape(lambda: Step.Lambda) {
        for (bound in lambda.bound) {
            val content = walk.evaluate(bound)
            if (walk.state == null) return
            if (content.isTracked) walk.refuseKeeping(content, bound.site, "a function value")
        }
        if (lambda.returned.isOwned) refuseValue(lambda.site, "creates a function value that returns ${lambda.returned}")
        for (parameter in lambda.parameters) if (parameter.type.ownership != Ownership.NONE) refuseValue(lambda.site, "creates a function value that receives ${parameter.type}")
        val inner = OwnershipWalk(walk.function, violations, walk.snapshot())
        inner.threads = walk.threads
        inner.evaluate(Step.Labeled(lambda.site, lambda.label, lambda.body))
    }

    fun merge(left: Content?, right: Content): Content {
        if (left == null || left.lambda === right.lambda) return left?.or(right) ?: right
        left.lambda?.let(::escape)
        right.lambda?.let(::escape)
        return left.copy(lambda = null) or right.copy(lambda = null)
    }

    fun refuseCapture(content: Content, variable: Variable, site: Site) {
        val loan = content.loans.first()
        val name = variable.name ?: loan.describe()
        violations.report(site, "captures `$name` in code that can run later", listOf(loan.cell.origin), "Use it in a lambda of an inline function or of a parameter with @Borrowed, or move the code out of the lambda.")
    }

    fun run(lambda: Step.Lambda, demand: Demand, receiver: Content?, site: Site): List<Access> {
        val before = walk.state?.copy() ?: return emptyList()
        val use = checkNotNull(demand.lambda)
        if (lambda.returned.isOwned) refuseValue(lambda.site, "creates a function value that returns ${lambda.returned}")
        if (use != LambdaUse.DURING_CALL) requireThreadSafe(lambda, use)
        val arrays = if (use == LambdaUse.PARALLEL) lendArrays(lambda) else emptyList()
        val recorder = Recorder(before)
        if (use != LambdaUse.DURING_CALL) walk.threads++
        walk.recorders.add(recorder)
        walk.shut(before.cells.keys) {
            execute(lambda, demand.received)
            if (use != LambdaUse.SENT) {
                walk.state = State.join(before.copy(), walk.state)
                execute(lambda, demand.received)
            }
        }
        walk.recorders.removeLast()
        if (use != LambdaUse.DURING_CALL) walk.threads--
        if (use == LambdaUse.SENT) send(lambda, before, recorder, receiver)
        else walk.state = State.join(before, walk.state)
        walk.state?.contents?.keys?.removeAll(arrays.toSet())
        if (use == LambdaUse.PARALLEL) requireShared(recorder)
        return recorder.uses.map { (loan, _) -> Access(Content.PLAIN, loan.access, listOf(loan)) } + arrays.map { Access(Content(variable = it), Mode.SHARED) }
    }

    private fun execute(lambda: Step.Lambda, received: Mode) {
        val guard = Frame.Guard(null)
        walk.frames.add(guard)
        val depth = walk.depth++
        val known = walk.state?.cells?.keys?.toSet().orEmpty()
        for (parameter in lambda.parameters) receive(parameter, received)
        walk.evaluate(Step.Labeled(lambda.site, lambda.label, lambda.body))
        walk.depth = depth
        walk.moves.endScope(depth, lambda.site)
        walk.frames.removeLast()
        for ((place, thrown) in guard.thrown) {
            val (state) = thrown
            for (cell in state.cells.keys.toList()) if (cell !in known && cell.depth > depth) walk.moves.requireGone(state, cell, place, "left by an exception")
        }
    }

    private fun receive(parameter: Variable, mode: Mode) {
        val state = walk.state ?: return
        if (parameter.type.ownership == Ownership.NONE) return state.contents.set(parameter, Content.PLAIN)
        val cell = walk.cell(parameter, parameter.name, parameter.type, parameter.site, mode)
        cell.ending = "ended"
        state.cells[cell] = Status.BORROWED
        state.contents[parameter] = Content.of(Loan.whole(cell))
    }

    private fun send(lambda: Step.Lambda, before: State, recorder: Recorder, receiver: Content?) {
        val after = walk.state
        walk.state = before
        for ((cell, site) in recorder.moved) {
            if (after != null) walk.moves.requireGone(after, cell, lambda.site, "moved into a job")
            cell.type.sendObstacle?.let { refuseSending(Loan.whole(cell), site, MOVES, it, "Send") }
            walk.moves.leave(cell, Gone(Departure.SENT, lambda.site))
        }
        val holder = receiver?.loans?.firstOrNull()?.cell
        for ((loan, site) in recorder.uses) {
            if (loan.cell in recorder.moved) continue
            if (loan.access == Mode.EXCLUSIVE) loan.type.sendObstacle?.let { refuseSending(loan, site, "changes", it, "Send") }
            else loan.type.shareObstacle?.let { refuseSending(loan, site, "uses", it, "Sync") }
            if (holder?.access == Mode.OWNED) before.holds.add(Hold(holder, loan, site, Holder.JOB))
            else violations.report(site, "uses ${loan.describe()} in a job that this function does not wait for", listOf(loan.cell.origin), "Start the job in the function that creates the scope, or move the value into the job.")
        }
    }

    private fun refuseSending(loan: Loan, site: Site, action: String, obstacle: String, annotation: String) =
        violations.report(site, "$action ${loan.describe()} ${if (action == MOVES) "to" else "in"} another thread, but $obstacle", listOf(loan.cell.origin), "Use a type that is @$annotation, or keep the value in this thread.")

    private fun lendArrays(lambda: Step.Lambda): List<Variable> {
        val arrays = capturedArrays(lambda).distinct()
        for (array in arrays) {
            val cell = Cell(array.name, array.type, array.site, Mode.SHARED)
            walk.state?.contents?.put(array, Content.of(Loan(cell, emptyList(), Mode.SHARED, isWhole = false, array.type)))
        }
        return arrays
    }

    private fun capturedArrays(lambda: Step.Lambda): List<Variable> = lambda.captures.filterNot { it.isHidden }.map { it.variable }.flatMap { variable ->
        val content = contentOf(variable)
        if (isLent(variable, content)) listOf(variable) else content.lambda?.let(::capturedArrays).orEmpty()
    }

    private fun isLent(variable: Variable, content: Content): Boolean =
        !variable.isMutable && variable.type.isReadableArray && content.lambda == null && !content.isTracked

    private fun contentOf(variable: Variable): Content = walk.state?.contents?.get(variable) ?: walk.outerContent(variable) ?: Content.PLAIN

    private fun requireShared(recorder: Recorder) {
        for ((loan, site) in recorder.uses) {
            if (loan.access == Mode.EXCLUSIVE) {
                violations.report(site, "changes ${loan.describe()} from several threads at once", listOf(loan.cell.origin), "Give every job its own part of it, or keep it in a Mutex.")
            } else if (!loan.cell.type.isReadableArray) {
                loan.type.readObstacle?.let { refuseSending(loan, site, "uses", it, "Sync") }
            }
        }
    }

    private fun requireThreadSafe(lambda: Step.Lambda, use: LambdaUse) {
        for (capture in lambda.captures) {
            val variable = capture.variable
            val content = contentOf(variable)
            if (content.lambda != null) requireThreadSafe(content.lambda, use)
            if (content.lambda != null || content.isTracked || use == LambdaUse.PARALLEL && !capture.isHidden && isLent(variable, content)) continue
            val obstacle = if (variable.isMutable) ValueType.CHANGING else (if (use == LambdaUse.PARALLEL) variable.type.readObstacle else variable.type.shareObstacle) ?: continue
            val advice = if (obstacle == ValueType.CHANGING) "Copy it into a val first, or use an atomic value." else "Use a type that is @Sync, or create the value inside the job."
            violations.report(capture.site, "uses `${variable.name}` in another thread, but $obstacle", listOf("declared" to variable.site), advice)
        }
        for (bound in lambda.bound) {
            val content = walk.evaluate(bound)
            if (content.isTracked) walk.refuseKeeping(content, bound.site, "a job")
        }
    }

    private companion object {
        const val MOVES = "moves"
    }
}
