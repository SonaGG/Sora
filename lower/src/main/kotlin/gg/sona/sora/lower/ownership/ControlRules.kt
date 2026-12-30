package gg.sona.sora.lower.ownership

internal class ControlRules(private val walk: OwnershipWalk) {
    fun block(step: Step.Block, sink: Sink?): Content {
        val outer = walk.depth++
        var content = Content.PLAIN
        for ((index, part) in step.steps.withIndex()) content = walk.evaluate(part, sink.takeIf { index == step.steps.lastIndex })
        walk.depth = outer
        if (walk.state == null) return Content.PLAIN
        walk.moves.promote(content, outer)
        walk.moves.endScope(outer, step.site)
        return content
    }

    fun labeled(label: Label, body: Step, site: Site, sink: Sink?): Content {
        val target = Frame.Target(label, walk.depth, sink)
        walk.frames.add(target)
        walk.depth++
        val content = walk.evaluate(body, sink)
        walk.depth = target.depth
        walk.frames.removeLast()
        if (walk.state != null) arrive(target, content, site)
        walk.state = target.state
        return target.content ?: Content.PLAIN
    }

    fun jump(step: Step.Jump): Content {
        val index = walk.frames.indexOfLast { it is Frame.Target && it.label === step.label }
        check(index >= 0) { "No target of the jump at ${step.site.position}" }
        val target = walk.frames[index] as Frame.Target
        val content = step.value?.let { walk.evaluate(it, target.sink) } ?: Content.PLAIN
        if (walk.state == null) return Content.PLAIN
        walk.moves.promote(content, target.depth)
        val frames = walk.frames.toList()
        for (inner in walk.frames.lastIndex downTo index + 1) {
            val finalizer = (walk.frames[inner] as? Frame.Guard)?.finalizer
            walk.frames.removeLast()
            if (finalizer != null) walk.evaluate(finalizer)
        }
        if (walk.state != null) arrive(target, content, step.site)
        walk.frames.clear()
        walk.frames.addAll(frames)
        walk.state = null
        return Content.PLAIN
    }

    fun arrive(target: Frame.Target, content: Content, site: Site) {
        walk.moves.promote(content, target.depth)
        target.arrive(content, site)
        walk.moves.endScope(target.depth, site, "left")
        target.content = walk.lambdas.merge(target.content, content)
        target.state = State.join(target.state, walk.state)
    }

    fun choice(step: Step.Choice, sink: Sink?): Content {
        var joined: State? = null
        var content: Content? = null
        for (branch in step.branches) {
            val (met, failed) = test(branch.condition)
            walk.state = met
            val value = walk.evaluate(branch.value, sink)
            if (walk.state != null) {
                joined = State.join(joined, walk.state)
                content = walk.lambdas.merge(content, value)
            }
            walk.state = failed
            if (failed == null) break
        }
        walk.state = State.join(joined, walk.state)
        return content ?: Content.PLAIN
    }

    fun loop(step: Step.Loop): Content {
        val exit = Frame.Target(step.exit, walk.depth, null)
        walk.frames.add(exit)
        var head = checkNotNull(walk.state)
        var failed: State?
        while (true) {
            walk.state = head.copy()
            if (step.testsFirst) {
                val (met, end) = test(step.condition)
                failed = end
                walk.state = met
                body(step)
            } else {
                body(step)
                val (met, end) = if (walk.state == null) null to null else test(step.condition)
                failed = end
                walk.state = met
            }
            val next = State.join(head, walk.state) ?: head
            if (next == head) break
            head = next
        }
        walk.frames.removeLast()
        walk.state = State.join(failed, exit.state)
        return Content.PLAIN
    }

    private fun body(step: Step.Loop) {
        val body = step.body ?: return
        labeled(step.next, body, step.site, null)
    }

    fun test(step: Step): Pair<State?, State?> {
        val state = walk.state ?: return null to null
        return when (step) {
            is Step.Truth -> if (step.value) state to null else null to state
            is Step.Not -> test(step.value).let { (met, failed) -> failed to met }
            is Step.IsNull -> testNull(step)
            is Step.Choice -> testChoice(step)
            else -> {
                val content = walk.evaluate(step)
                if (walk.state != null) walk.access.use(content, Mode.SHARED, step.site)
                walk.state to walk.state?.copy()
            }
        }
    }

    private fun testNull(step: Step.IsNull): Pair<State?, State?> {
        val content = walk.evaluate(step.value)
        val state = walk.state ?: return null to null
        walk.access.use(content, Mode.SHARED, step.site)
        if (content.isNull) return state to null
        val other = state.copy()
        refine(content, isNull = true)
        walk.state = other
        refine(content, isNull = false)
        walk.state = state
        return state to other
    }

    private fun testChoice(step: Step.Choice): Pair<State?, State?> {
        var met: State? = null
        var failed: State? = null
        for (branch in step.branches) {
            val (entered, skipped) = test(branch.condition)
            walk.state = entered
            val (valueMet, valueFailed) = test(branch.value)
            met = State.join(met, valueMet)
            failed = State.join(failed, valueFailed)
            walk.state = skipped
        }
        return met to State.join(failed, walk.state)
    }

    fun refine(content: Content, isNull: Boolean) {
        val loan = content.loans.singleOrNull()?.takeIf { it.isWhole } ?: return
        walk.state?.change(loan.cell) { if (isNull) it.copy(isLive = false, isEmpty = true) else it.copy(isEmpty = false) }
    }
}
