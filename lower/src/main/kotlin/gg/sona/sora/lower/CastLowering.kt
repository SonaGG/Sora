package gg.sona.sora.lower

import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.TypeOperator
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class CastLowering(private val context: LoweringContext, private val function: FunctionLowering) {
    private val program = context.program
    private val tree = context.tree
    private val builder = context.builder
    private val flow = context.flow

    fun lower(node: Int): Int {
        val operator = TypeOperator.entries[tree[node, Slot.OPERATOR]]
        if (operator == TypeOperator.IMPLICIT_CAST) bind(node)
        if (operator in IMPLICIT) return convert(tree[node, Slot.VALUE], node, function.representation(node))
        if (operator == TypeOperator.SAM_CONVERSION) return function.references.convert(node)
        val value = function.lower(tree[node, Slot.VALUE], Representation.REFERENCE)
        if (!flow.isReachable) return Flow.NONE
        val type = if (operator == TypeOperator.CAST) erasingSuspension(operand(node), tree[node, Slot.VALUE]) else operand(node)
        return when (operator) {
            TypeOperator.INSTANCEOF -> isInstance(value, type)
            TypeOperator.NOT_INSTANCEOF -> builder.binary(MirOp.XOR, isInstance(value, type), builder.const(MirType.I1, 1))
            TypeOperator.SAFE_CAST -> function.coerce(castOrNull(value, type), Representation.REFERENCE, function.representation(node))
            TypeOperator.CAST -> function.coerce(value.also { require(it, type) }, Representation.REFERENCE, function.representation(node))
            else -> throw UnsupportedFeatureException("Type operator $operator")
        }
    }

    fun forward(node: Int, representation: Representation): Int {
        bind(node)
        return function.lower(tree[node, Slot.VALUE], representation)
    }

    private fun bind(node: Int) =
        TypeInference(context.scope, context.container).bindNameless(tree[node, Slot.TYPE], tree[tree[node, Slot.VALUE], Slot.TYPE])

    private fun operand(node: Int): Bounds {
        val bounds = program.bounds.of(context.scope, tree[node, Slot.OPERAND_TYPE], context.container)
        return bounds.copy(types = bounds.types.take(1))
    }

    private fun erasingSuspension(type: Bounds, value: Int): Bounds {
        val plain = type.types.singleOrNull()?.let(program.resolver::withoutSuspension) ?: return type
        if (bounds(value).types.none { program.resolver.isSubclass(it, plain) }) return type
        program.dispatch.acceptsUnsuspending()
        return type.copy(types = listOf(plain))
    }

    private fun checked(node: Int, target: Int, expected: Representation): Int {
        val value = function.lower(node, Representation.REFERENCE)
        if (flow.isReachable) check(value, bounds(node), bounds(target), acceptsNull = !expected.isPrimitive)
        return function.coerce(value, Representation.REFERENCE, expected)
    }

    private fun convert(node: Int, target: Int, expected: Representation): Int {
        val actual = function.representation(node)
        val isPossible = !actual.isPrimitive || !expected.isPrimitive || actual.type == expected.type
        if (program.checksCasts && actual == Representation.REFERENCE && expected.isValue) return checked(node, target, expected)
        if (isPossible) return function.lower(node, expected)
        function.lower(node, actual)
        return if (flow.isReachable) function.fail("ClassCastException") else Flow.NONE
    }

    fun isInstance(value: Int, type: Bounds): Int {
        val result = flow.join(Representation.BOOLEAN)
        val isNull = flow.split(builder.compare(IntPredicate.EQ, value, builder.nullRef()))
        flow.jump(result, builder.const(MirType.I1, if (type.acceptsNull) 1 else 0))
        flow.enterFalse(isNull)
        val matches = type.types.map { builder.call(program.typeTests.test(it), MirType.I1, value) }
        flow.jump(result, matches.reduceOrNull { left, right -> builder.binary(MirOp.AND, left, right) } ?: builder.const(MirType.I1, 1))
        return flow.place(result)
    }

    fun require(value: Int, type: Bounds) {
        if (type.types.isEmpty() && type.acceptsNull) return
        val done = flow.join()
        val isMatch = flow.split(isInstance(value, type))
        flow.jump(done)
        flow.enterFalse(isMatch)
        fail(value, type.types)
        flow.place(done)
    }

    fun refine(value: Int, from: Representation, source: () -> Bounds, node: Int, expected: Representation): Int {
        val own = function.representation(node)
        if (own == Representation.NOTHING || !flow.isReachable) return function.coerce(value, from, own)
        if (expected == Representation.UNIT) return Flow.NONE
        if (from != Representation.REFERENCE) return function.coerce(function.coerce(value, from, own), own, expected)
        val isKept = expected == Representation.REFERENCE && own != Representation.UNIT
        if (program.checksCasts) check(value, source(), bounds(node), isKept || !own.isPrimitive || own.isNullable)
        return if (isKept) value else function.coerce(function.coerce(value, from, own), own, expected)
    }

    fun check(value: Int, source: Bounds, target: Bounds, acceptsNull: Boolean) {
        val missing = program.bounds.missing(source, target).filterNot { it.name.startsWith(SUSPENDING) }
        if (missing.isNotEmpty()) require(value, Bounds(missing, acceptsNull))
    }

    fun bounds(node: Int): Bounds = program.bounds.of(context.scope, tree[node, Slot.TYPE], context.container)

    private fun castOrNull(value: Int, type: Bounds): Int {
        val result = flow.join(Representation.REFERENCE)
        val isMatch = flow.split(isInstance(value, type))
        flow.jump(result, value)
        flow.enterFalse(isMatch)
        flow.jump(result, builder.nullRef())
        return flow.place(result)
    }

    private fun fail(value: Int, types: List<Declaration>) {
        val isNull = flow.split(builder.compare(IntPredicate.EQ, value, builder.nullRef()))
        function.fail("NullPointerException")
        flow.enterFalse(isNull)
        val type = types.firstOrNull()
        if (type == null) {
            builder.unreachable()
            flow.stop()
            return
        }
        program.classes.needsNames = true
        val name = builder.objectAddress(program.string(program.classes.names.ofType(type).text))
        val message = builder.call(program.runtime.castMessage, MirType.REF, value, name)
        flow.fail(program.throwers.withMessage("ClassCastException"), message)
    }

    private companion object {
        val IMPLICIT = setOf(TypeOperator.IMPLICIT_CAST, TypeOperator.IMPLICIT_NOTNULL, TypeOperator.IMPLICIT_COERCION_TO_UNIT)
        const val SUSPENDING = "kotlin.coroutines/SuspendFunction"
    }
}
