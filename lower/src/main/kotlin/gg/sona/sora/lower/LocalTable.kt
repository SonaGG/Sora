package gg.sona.sora.lower

import gg.sona.sora.klib.Slot

internal class LocalTable(private val context: LoweringContext, private val members: MemberLowering) {
    private val program = context.program
    private val source = context.source
    private val flow = context.flow
    private val locals = HashMap<Int, Local>()
    private val lambdas = HashMap<Int, InlineLambda>()
    var type: Declaration? = null
    var self = Flow.NONE

    fun bind(symbol: Int, value: Int, representation: Representation) {
        locals[symbol] = Local(value, isMutable = false, representation)
    }

    fun bind(symbol: Int, lambda: InlineLambda) {
        lambdas[symbol] = lambda
    }

    fun lambda(symbol: Int): InlineLambda? = if (lambdas.isEmpty()) null else lambdas[symbol]

    fun declare(symbol: Int, local: Local) {
        locals[symbol] = local
    }

    fun enter(owner: Declaration, instance: Int, representation: Representation) {
        type = owner
        self = instance
        bind(receiver(owner), instance, representation)
    }

    fun value(local: Local): Int = if (local.isMutable) flow.read(local.value) else local.value

    fun find(symbol: Int): Local = locals[symbol] ?: lambda(symbol)?.materialize() ?: enclosing(symbol)
        ?: throw UnsupportedFeatureException("Captured variable ${source.name(context.reference(symbol))} in ${type?.name}")

    private fun receiver(owner: Declaration): Int = owner.tree[owner[Slot.THIS_RECEIVER], Slot.SYMBOL]

    private fun enclosing(symbol: Int): Local? {
        var owner = type
        var instance = self
        while (owner != null && !program.types.isUnboxed(owner)) {
            val shape = program.shapes.of(owner)
            shape.find(symbol)?.let { return Local(members.load(instance, it), isMutable = false, it.representation) }
            val outer = shape.outer ?: return null
            instance = members.load(instance, outer)
            owner = owner.owner
            if (owner != null && receiver(owner) == symbol) return Local(instance, isMutable = false, Representation.REFERENCE)
        }
        return null
    }
}
