package gg.sona.sora.lower.ownership

internal class ExceptionRules(private val walk: OwnershipWalk) {
    private val caught = HashMap<Variable, Frame.Guard>()

    fun interrupt(site: Site) {
        val state = walk.state ?: return
        requireFilledFields(state, site)
        nearest()?.interrupt(state)
        for ((cell, status) in state.cells) if (status.isLive && cell.access == Mode.OWNED) cell.owner?.let { walk.closings.require(it) }
    }

    fun raise(step: Step.Throw): Content {
        val content = walk.evaluate(step.value)
        val state = walk.state ?: return Content.PLAIN
        if (content.isTracked) walk.refuseKeeping(content, step.site, "an exception")
        val origin = caught[content.variable]
        if (origin == null) leave(step.site, step.types) else rethrow(origin, state)
        walk.state = null
        return Content.PLAIN
    }

    private fun rethrow(origin: Frame.Guard, state: State) {
        nearest()?.interrupt(state)
        for ((site, raised) in origin.thrown.toList()) {
            val (thrown, types) = raised
            walk.state = state.copy().also { copy ->
                for (cell in state.cells.keys) if (thrown.cells[cell]?.isLive != true) copy.change(cell) { it.copy(isLive = false) }
            }
            leave(site, types)
        }
    }

    fun leave(site: Site, types: Set<String>) {
        val state = walk.state ?: return
        if (site.isForeign) interrupt(site) else nearest()?.raise(site, state, types) ?: leaveFunction(site, state)
        walk.state = null
    }

    private fun leaveFunction(site: Site, state: State) {
        val role = walk.self?.let { walk.function.self?.role }
        for (cell in state.cells.keys.toList()) {
            val isOwned = when {
                cell.parent != null -> role != SelfRole.WRITER
                cell === walk.self -> role == SelfRole.CONSUMER && cell.fields.isEmpty()
                else -> true
            }
            if (isOwned) walk.moves.requireGone(state, cell, site, "left by an exception")
        }
    }

    fun attempt(step: Step.Attempt, sink: Sink?): Content {
        val guard = Frame.Guard(step.finalizer)
        var content = guarded(guard) { walk.evaluate(step.body, sink) }
        var normal = walk.state
        val late = Frame.Guard(step.finalizer)
        for (handler in step.handlers) {
            walk.state = guard.thrown.values.fold(guard.interrupted?.copy()) { state, (thrown, _) -> State.join(state, thrown) } ?: break
            unlock()
            keepLost()
            caught[handler.variable] = guard
            val value = guarded(late) { walk.evaluate(handler.body, sink) }
            if (walk.state == null) continue
            walk.moves.promote(value, walk.depth)
            walk.moves.endScope(walk.depth, step.site, "lost when an exception leaves the block")
            normal = State.join(normal, walk.state)
            content = walk.lambdas.merge(content, value)
        }
        val isCaught = step.handlers.any { it.type == THROWABLE }
        val interrupted = finish(step, State.join(guard.interrupted.takeUnless { isCaught }, late.interrupted))
        val types = step.handlers.map { it.type }
        val thrown = guard.thrown.filterValues { (_, supertypes) -> types.none { it == THROWABLE || it in supertypes } }.toList() + late.thrown.toList()
        for ((site, raised) in thrown) {
            walk.state = finish(step, raised.first)
            leave(site, raised.second)
        }
        if (interrupted != null) nearest()?.interrupt(interrupted)
        walk.state = finish(step, normal)
        return if (walk.state == null) Content.PLAIN else content
    }

    private inline fun guarded(guard: Frame.Guard, action: () -> Content): Content {
        walk.frames.add(guard)
        val depth = walk.depth++
        val content = action()
        walk.depth = depth
        walk.frames.removeLast()
        return content
    }

    private fun finish(step: Step.Attempt, state: State?): State? {
        walk.state = state ?: return null
        unlock()
        if (step.finalizer != null) {
            keepLost()
            walk.depth++
            walk.evaluate(step.finalizer)
            walk.depth--
        }
        return walk.state
    }

    private fun keepLost() {
        val depth = walk.depth + 1
        for (cell in walk.state?.cells?.keys.orEmpty()) if (cell.depth > depth) cell.depth = depth
    }

    private fun unlock() {
        walk.state?.holds?.removeAll { it.user == Holder.LOCK && it.holder.depth > walk.depth }
    }

    private fun nearest(): Frame.Guard? = walk.frames.lastOrNull { it is Frame.Guard } as Frame.Guard?

    private fun requireFilledFields(state: State, site: Site) {
        val self = walk.self?.takeIf { it.access == Mode.EXCLUSIVE } ?: return
        for (field in self.fields.values) {
            val gone = state.cells[field]?.gone?.takeIf { it.site != site } ?: continue
            if (gone.receiver?.let(state.cells::get)?.isLive == true) continue
            val advice = "Take the old value into a variable, store a new one in the field, and only then use the old one."
            walk.violations.report(site, "calls other code while the field ${field.describe()} is empty", listOf(gone.departure.past to gone.site), advice)
            state.cells[field] = Status.EMPTY
        }
    }

    private companion object {
        const val THROWABLE = "kotlin/Throwable"
    }
}
