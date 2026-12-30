package gg.sona.sora.lower.ownership

import java.util.IdentityHashMap

internal class OwnershipWalk(val function: CheckedFunction, val violations: Violations, private val outer: State? = null) {
    var state: State? = State()
    var depth = 0
    var threads = 0
    var self: Cell? = null
    val frames = ArrayList<Frame>()
    val recorders = ArrayList<Recorder>()
    val barriers = ArrayList<Set<Cell>>()
    val closings: Closings get() = violations.closings
    val access = AccessRules(this)
    val moves = MoveRules(this)
    val lambdas = LambdaRules(this)
    private val control = ControlRules(this)
    private val exceptions = ExceptionRules(this)
    private val variables = VariableRules(this)
    private val fields = FieldRules(this)
    val calls = CallRules(this)
    private val cells = IdentityHashMap<Any, Cell>()
    private val statics = HashMap<String, Cell>()

    fun cell(key: Any, name: String?, type: ValueType, site: Site, access: Mode = Mode.OWNED): Cell =
        cells.getOrPut(key) { Cell(name, type, site, access) }.also {
            it.depth = depth
            it.isClosed = false
            if (key is Variable && access == Mode.OWNED && !site.isTrusted) it.owner = key.owner
        }

    fun isShut(cell: Cell): Boolean = barriers.any { cell in it }

    inline fun <T> shut(cells: Collection<Cell>, action: () -> T): T {
        barriers.add(cells.toSet())
        return action().also { barriers.removeLast() }
    }

    fun static(name: String, type: ValueType, site: Site): Loan =
        Loan(statics.getOrPut(name) { Cell(name, type, site, Mode.SHARED) }, emptyList(), Mode.SHARED, isWhole = false, type)

    fun evaluate(step: Step, sink: Sink? = null): Content {
        if (state == null) return Content.PLAIN
        when (step) {
            is Step.Block -> return control.block(step, sink)
            is Step.Labeled -> return control.labeled(step.label, step.body, step.site, sink)
            is Step.Choice -> return control.choice(step, sink)
            is Step.Attempt -> return exceptions.attempt(step, sink)
            is Step.Invoke -> return lambdas.invoke(step, sink)
            is Step.Reserved -> return variables.reserve(step, sink)
            else -> Unit
        }
        val content = leaf(step)
        if (sink == null || state == null) return content
        sink.accept(content, step.site)
        return Content.PLAIN
    }

    private fun leaf(step: Step): Content = when (step) {
        is Step.Plain -> plain(step)
        is Step.Kept -> kept(step)
        is Step.Null -> Content.NULL
        is Step.Never -> Content.PLAIN.also { state = null }
        is Step.Truth, is Step.Not, is Step.IsNull -> {
            val (met, failed) = control.test(step)
            state = State.join(met, failed)
            Content.PLAIN
        }
        is Step.NotNull -> evaluate(step.value).also {
            access.use(it, Mode.SHARED, step.site)
            exceptions.interrupt(step.site)
            control.refine(it, isNull = false)
        }
        is Step.Uncertain -> evaluate(step.value).let { content ->
            content.copy(loans = content.loans.map { if (it.access == Mode.OWNED) it.copy(access = Mode.EXCLUSIVE) else it })
        }
        is Step.Read -> variables.read(step)
        is Step.Declare -> variables.declare(step)
        is Step.Assign -> variables.assign(step)
        is Step.ReadField -> fields.read(step)
        is Step.WriteField -> fields.write(step)
        is Step.Singleton -> fields.singleton(step)
        is Step.Call -> calls.call(step)
        is Step.Agree -> calls.agree(step)
        is Step.Received -> calls.receive(step)
        is Step.Require -> calls.require(step)
        is Step.Lambda -> Content(lambda = step)
        is Step.Jump -> control.jump(step)
        is Step.Loop -> control.loop(step)
        is Step.Throw -> exceptions.raise(step)
        is Step.Nested -> nested(step)
        is Step.Block, is Step.Labeled, is Step.Choice, is Step.Attempt, is Step.Invoke, is Step.Reserved -> error("$step has parts")
    }

    fun labeled(label: Label, body: Step, site: Site, sink: Sink?): Content = control.labeled(label, body, site, sink)

    fun outerContent(variable: Variable): Content? = outer?.contents?.get(variable)

    fun snapshot(): State = State().also { snapshot ->
        outer?.let { snapshot.contents.putAll(it.contents) }
        state?.let { snapshot.contents.putAll(it.contents) }
    }

    fun interrupt(site: Site) = exceptions.interrupt(site)

    fun leaveByThrowing(site: Site, types: Set<String>) = exceptions.leave(site, types)

    private fun plain(step: Step.Plain): Content {
        for (part in step.parts) {
            val content = evaluate(part)
            if (state == null) return Content.PLAIN
            content.lambda?.let(lambdas::escape)
            access.use(content, Mode.SHARED, part.site)
        }
        if (step.canThrow) interrupt(step.site)
        return Content.PLAIN
    }

    private fun kept(step: Step.Kept): Content {
        for (part in step.parts) {
            val content = evaluate(part)
            if (state == null) return Content.PLAIN
            content.lambda?.let(lambdas::escape)
            if (content.isTracked) refuseKeeping(content, part.site, step.place)
        }
        return Content.PLAIN
    }

    fun refuseKeeping(content: Content, site: Site, place: String) {
        val loan = content.loans.first()
        val isOwner = loan.isWhole && loan.access == Mode.OWNED
        val advice = when {
            isOwner -> "Keep it in a variable or in a field of a class with @Owned."
            else -> "A borrow ends with the function that received it. Pass the owner on, or copy what is needed."
        }
        violations.report(site, "stores ${if (isOwner) "" else "a borrow of "}${loan.describe()} in $place", listOf(loan.cell.origin), advice)
        if (isOwner) moves.forget(loan, site)
    }

    private fun nested(step: Step.Nested): Content {
        for (nested in step.functions) FunctionRules(nested, violations, snapshot()).check()
        return Content.PLAIN
    }
}
