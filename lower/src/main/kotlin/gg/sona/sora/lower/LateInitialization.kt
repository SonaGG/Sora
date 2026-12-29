package gg.sona.sora.lower

import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.mir.IntPredicate

internal class LateInitialization(private val context: LoweringContext, private val function: FunctionLowering) {
    private val program = context.program
    private val tree = context.tree
    private val flow = context.flow
    private val builder = context.builder

    fun check(field: Declaration, value: Int): Int =
        if (field.isUncheckedLateinit) check(value, checkNotNull(field.parent).simpleName) else value

    fun check(symbol: Int, value: Int): Int = program.sharedVariables.lateName(context.source, symbol)?.let { check(value, it) } ?: value

    fun isInitialized(name: String, node: Int): Int? {
        if (name != IS_INITIALIZED || context.source.library.sharesVariables) return null
        val reference = tree[node, Slot.ARGUMENTS]
        if (tree.kind(reference) != NodeKind.RICH_PROPERTY_REFERENCE) return null
        val property = property(reference) ?: return null
        val field = property.members.firstOrNull { it.kind == NodeKind.FIELD } ?: return null
        val receiver = context.children(reference, Slot.ARGUMENTS).firstOrNull()?.let { function.lower(it, Representation.REFERENCE) } ?: Flow.NONE
        if (!flow.isReachable) return Flow.NONE
        return builder.compare(IntPredicate.NE, function.members.read(field, receiver), builder.nullRef())
    }

    private fun property(reference: Int): Declaration? {
        program.resolver.declared(context.scope, SymbolReference(tree[reference, Slot.REFLECTION_TARGET]))?.let { return it }
        val body = Bodies.decode(context.source, tree, tree[reference, Slot.GETTER_FUNCTION]) ?: return null
        val returned = context.children(body, Slot.STATEMENTS).lastOrNull { tree.kind(it) == NodeKind.RETURN } ?: return null
        val call = tree[returned, Slot.VALUE]
        return if (tree.kind(call) == NodeKind.CALL) context.resolve(call).parent else null
    }

    private fun check(value: Int, name: String): Int {
        val done = flow.join()
        val isMissing = flow.split(builder.compare(IntPredicate.EQ, value, builder.nullRef()))
        val message = builder.objectAddress(program.string("lateinit property $name has not been initialized"))
        flow.fail(program.throwers.withMessage("UninitializedPropertyAccessException"), message)
        flow.enterFalse(isMissing)
        flow.jump(done)
        flow.place(done)
        return value
    }

    private companion object {
        const val IS_INITIALIZED = "kotlin/isInitialized.<get-isInitialized>"
    }
}
