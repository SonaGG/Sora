package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.ParameterFlags
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.VariableFlags

internal class LocalTable(private val context: LoweringContext, private val function: FunctionLowering, private val members: MemberLowering) {
    private val program = context.program
    private val source = context.source
    private val tree = context.tree
    private val flow = context.flow
    private val locals = HashMap<Int, Local>()
    private val lambdas = HashMap<Int, InlineLambda>()
    var type: Declaration? = null
    var self = Flow.NONE

    fun bind(symbol: Int, value: Int, representation: Representation) {
        locals[symbol] = Local(value, isMutable = false, representation, program.sharedVariables.contains(source, symbol))
    }

    fun bind(owner: Declaration, parameter: Int, value: Int, representation: Representation) {
        val symbol = owner.tree[parameter, Slot.SYMBOL]
        if (!ParameterFlags(owner.tree[parameter, Slot.FLAGS]).isAssignable) return bind(symbol, value, representation)
        program.sharedVariables.prepare(owner)
        declare(symbol, value, isMutable = true, representation)
    }

    fun bind(symbol: Int, lambda: InlineLambda) {
        lambdas[symbol] = lambda
    }

    fun lambda(symbol: Int): InlineLambda? = if (lambdas.isEmpty()) null else lambdas[symbol]

    fun declare(symbol: Int, local: Local) {
        locals[symbol] = local
    }

    fun declare(symbol: Int, value: Int, isMutable: Boolean, representation: Representation) {
        if (program.sharedVariables.contains(source, symbol)) return bind(symbol, share(value, representation), Representation.REFERENCE)
        declare(symbol, Local(if (isMutable) flow.declare(value, representation) else value, isMutable, representation))
    }

    fun declareVariable(node: Int) {
        val initial = tree[node, Slot.INITIAL_VALUE]
        val symbol = tree[node, Slot.SYMBOL]
        val isLate = program.sharedVariables.lateName(source, symbol) != null
        val representation = (context.unboxed.of(symbol) ?: function.representation(node)).let { if (isLate && !it.isReference) Representation.REFERENCE else it }
        val value = when {
            initial != IrTree.NONE -> function.lower(initial, representation)
            isLate -> context.builder.nullRef()
            function.closings.isOwner(symbol) -> context.heap.absent(representation)
            else -> Flow.NONE
        }
        if (!flow.isReachable) return
        declare(symbol, value, VariableFlags(tree[node, Slot.FLAGS]).isVar || initial == IrTree.NONE, representation)
        function.closings.open(symbol)
    }

    fun read(node: Int, representation: Representation = function.representation(node)): Int {
        val local = find(tree[node, Slot.SYMBOL])
        if (representation == Representation.NOTHING) return function.fail("ClassCastException")
        val value = function.coerce(function.lateness.check(tree[node, Slot.SYMBOL], value(local)), local.representation, representation)
        function.closings.read(node)
        return value
    }

    fun write(node: Int): Int {
        val local = find(tree[node, Slot.SYMBOL])
        val value = function.lower(tree[node, Slot.VALUE], local.representation)
        if (!flow.isReachable) return Flow.NONE
        val owner = function.closings.replace(node)
        if (!flow.isReachable) return Flow.NONE
        write(local, value)
        if (owner != null) function.closings.fill(owner, node)
        return Flow.NONE
    }

    fun write(local: Local, value: Int) =
        if (local.isShared) members.store(local.value, program.sharedVariables.element, value) else flow.write(local.value, value)

    fun enter(owner: Declaration, instance: Int, representation: Representation) {
        type = owner
        self = instance
        bind(receiver(owner), instance, representation)
    }

    fun value(local: Local): Int = when {
        local.isShared -> members.load(local.value, program.sharedVariables.element)
        local.isMutable -> flow.read(local.value)
        else -> local.value
    }

    fun find(symbol: Int, lent: MutableList<Int>? = null): Local = locals[symbol] ?: lambda(symbol)?.materialize(lent) ?: enclosing(symbol)
        ?: throw UnsupportedFeatureException("Captured variable ${source.name(context.reference(symbol))} in ${type?.name}")

    private fun share(value: Int, representation: Representation): Int {
        val holder = context.heap.allocate(program.sharedVariables.type.typeInfo, program.sharedVariables.type.layout)
        val content = if (value == Flow.NONE) context.builder.nullRef() else function.coerce(value, representation, Representation.REFERENCE)
        members.store(holder, program.sharedVariables.element, content)
        return holder
    }

    private fun receiver(owner: Declaration): Int = owner.tree[owner[Slot.THIS_RECEIVER], Slot.SYMBOL]

    private fun enclosing(symbol: Int): Local? {
        var owner = type
        var instance = self
        while (owner != null && !program.types.isUnboxed(owner)) {
            val shape = program.shapes.of(owner)
            shape.find(symbol)?.let { return Local(members.load(instance, it), isMutable = false, it.representation, program.sharedVariables.contains(source, symbol)) }
            val outer = shape.outer ?: return null
            instance = members.load(instance, outer)
            owner = owner.owner
            if (owner != null && receiver(owner) == symbol) return Local(instance, isMutable = false, outer.representation)
        }
        return null
    }
}
