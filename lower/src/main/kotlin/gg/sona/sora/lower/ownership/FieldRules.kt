package gg.sona.sora.lower.ownership

internal class FieldRules(private val walk: OwnershipWalk) {
    private val violations = walk.violations

    fun read(step: Step.ReadField): Content {
        val field = step.field
        val type = step.type
        if (step.receiver == null) return static(step)
        val receiver = walk.evaluate(step.receiver)
        if (walk.state == null) return Content.PLAIN
        val loan = receiver.loans.singleOrNull()
        val part = loan?.takeIf { it.isWhole && it.cell === walk.self }?.cell?.fields?.get(field.name)
        if (part != null) {
            walk.access.requirePresent(Loan.whole(part), step.site)
            return Content.of(Loan.whole(part))
        }
        if (receiver.isTracked && !useField(receiver, step.site)) return Content.PLAIN
        if (type.ownership == Ownership.NONE && field.ownership == Ownership.OWNED) return Content.PLAIN
        if (type.isCopied) return Content.PLAIN
        if (!receiver.isTracked && type.ownership == Ownership.NONE) return Content.PLAIN
        if (!receiver.isTracked) return Content.of(walk.static("${field.owner.substringAfterLast('/')}.${field.name}", type, step.site))
        val isShared = field.ownership == Ownership.VIEW && !field.isExclusive
        val loans = receiver.loans.map { it.inside(field.name, type) }
        return Content(if (isShared) loans.map { it.copy(access = Mode.SHARED) } else loans, broken = receiver.broken)
    }

    private fun useField(receiver: Content, site: Site): Boolean {
        if (receiver.broken != null) return walk.access.use(receiver, Mode.SHARED, site).let { false }
        var isPresent = true
        for (loan in receiver.loans) {
            isPresent = walk.access.requirePresent(loan, site) && isPresent
            for (recorder in walk.recorders) recorder.note(loan, Mode.SHARED, site)
            walk.access.requireFree(loan, Mode.SHARED, site)
        }
        return isPresent
    }

    private fun static(step: Step.ReadField): Content {
        val field = step.field
        if (walk.threads > 0) {
            val obstacle = if (field.isMutable) "it can change" else step.type.shareObstacle
            if (obstacle != null) violations.report(step.site, "uses the global ${field.name} in another thread, but $obstacle", advice = "Pass the value to the job, or keep it in a Mutex or an atomic value.")
        }
        return if (step.type.ownership == Ownership.NONE) Content.PLAIN else Content.of(walk.static(field.name, step.type, step.site))
    }

    fun singleton(step: Step.Singleton): Content {
        val obstacle = step.type.shareObstacle
        if (walk.threads > 0 && obstacle != null) violations.report(step.site, "uses the object ${step.type} in another thread, but $obstacle", advice = "Annotate it with @Sync when its functions can run in several threads at once.")
        return Content.PLAIN
    }

    fun write(step: Step.WriteField): Content {
        val receiver = step.receiver?.let(walk::evaluate) ?: Content.PLAIN
        if (walk.state == null) return Content.PLAIN
        if (step.type.isOwned && step.field.ownership != Ownership.VIEW) return writeOwned(step, receiver)
        val content = walk.evaluate(step.value)
        if (walk.state == null) return Content.PLAIN
        content.lambda?.let(walk.lambdas::escape)
        if (content.isTracked) keep(step, content)
        if (receiver.isTracked) walk.access.use(receiver, Mode.EXCLUSIVE, step.site)
        if (step.receiver == null && walk.threads > 0) violations.report(step.site, "changes the global ${step.field.name} in another thread", advice = "Keep it in a Mutex or an atomic value.")
        return Content.PLAIN
    }

    private fun keep(step: Step.WriteField, content: Content) {
        val field = step.field
        val isConstructed = walk.function.self?.role == SelfRole.CONSTRUCTOR && field.ownership == Ownership.VIEW
        if (!isConstructed || content.loans.any { !it.cell.access.isBorrow }) return walk.refuseKeeping(content, step.value.site, field.describe())
        walk.access.use(content, if (field.isExclusive) Mode.EXCLUSIVE else Mode.SHARED, step.site)
    }

    private fun writeOwned(step: Step.WriteField, receiver: Content): Content {
        val field = step.field
        val temporary = walk.cell(step, field.name, step.type, step.value.site)
        val sink = Sink(walk, temporary, Departure.MOVED)
        walk.evaluate(step.value, sink)
        val state = walk.state ?: return Content.PLAIN
        val value = state.cells.remove(temporary) ?: Status.EMPTY
        if (!sink.ownsContent) return walk.refuseKeeping(Content(sink.loans), step.value.site, field.describe()).let { Content.PLAIN }
        val part = receiver.loans.singleOrNull()?.takeIf { it.isWhole && it.cell === walk.self }?.cell?.fields?.get(field.name)
        when {
            part != null -> fill(part, value, step)
            field.isStatic && !field.isMutable -> Unit
            field.isStatic -> violations.report(step.site, "stores an owned value in the global variable `${field.name}`, which nothing closes", advice = "Make it a val, or keep it in a Mutex.")
            field.ownership != Ownership.OWNED -> violations.report(step.site, "stores an owned value in `${field.name}`, but ${field.owner} is not @Owned, so nothing closes it", advice = "Annotate ${field.owner.substringAfterLast('/')} with @Owned and close the field in its close().")
            receiver.isTracked && receiver.loans.all { it.cell === walk.self } -> walk.access.use(receiver, Mode.EXCLUSIVE, step.site)
            else -> violations.report(step.site, "replaces the owned field `${field.name}` from outside of its object", advice = "Add a function with @Exclusive to ${field.owner.substringAfterLast('/')} that closes the old value and stores the new one.")
        }
        return Content.PLAIN
    }

    private fun fill(part: Cell, value: Status, step: Step.WriteField) {
        val site = step.site
        val state = checkNotNull(walk.state)
        val old = state.cells[part]
        val isReplaced = old?.isLive == true && old.gone == null && step.isReplaceable
        if (isReplaced) {
            walk.access.requireFree(Loan.whole(part), Mode.OWNED, site)
            walk.closings.replace(checkNotNull(step.spot))
        } else if (old?.isLive == true) {
            val notes = listOfNotNull(old.gone?.let { "${it.departure.past} on another path" to it.site })
            violations.report(site, "overwrites the field ${part.describe()}, which still owns its old value", notes, "Take the old value into a variable first and close it afterwards.")
        }
        old?.gone?.receiver?.let { receiver ->
            val holding = state.cells[receiver]
            val owner = receiver.owner
            if (owner != null && holding?.isLive == true) if (holding.gone == null) walk.closings.refill(step.spot, owner) else walk.closings.refuse(owner)
        }
        walk.moves.end(Loan.whole(part), Broken("was replaced", site))
        state.cells[part] = value
        if (isReplaced) walk.interrupt(site)
    }
}
