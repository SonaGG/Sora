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
        if (operator in IMPLICIT) return convert(tree[node, Slot.VALUE], function.representation(node))
        if (operator == TypeOperator.SAM_CONVERSION) return function.references.convert(node)
        val value = function.lower(tree[node, Slot.VALUE], Representation.REFERENCE)
        if (!flow.isReachable) return Flow.NONE
        val type = program.types.erased(context.scope, tree[node, Slot.OPERAND_TYPE])
        return when (operator) {
            TypeOperator.INSTANCEOF -> isInstance(value, type)
            TypeOperator.NOT_INSTANCEOF -> builder.binary(MirOp.XOR, isInstance(value, type), builder.const(MirType.I1, 1))
            TypeOperator.SAFE_CAST -> castOrNull(value, type)
            TypeOperator.CAST -> function.coerce(cast(value, type), Representation.REFERENCE, function.representation(node))
            else -> throw UnsupportedFeatureException("Type operator $operator")
        }
    }

    private fun convert(node: Int, expected: Representation): Int {
        val actual = function.representation(node)
        val isPossible = !actual.isPrimitive || !expected.isPrimitive || actual.type == expected.type
        if (isPossible) return function.lower(node, expected)
        function.lower(node, actual)
        if (flow.isReachable) flow.fail(program.throwers.of("ClassCastException"))
        return Flow.NONE
    }

    private fun isInstance(value: Int, type: ErasedType): Int {
        val result = flow.join(Representation.BOOLEAN)
        val isNull = flow.split(builder.compare(IntPredicate.EQ, value, builder.nullRef()))
        flow.jump(result, builder.const(MirType.I1, if (type.acceptsNull) 1 else 0))
        flow.enterFalse(isNull)
        flow.jump(result, matches(value, type))
        return flow.place(result)
    }

    private fun matches(value: Int, type: ErasedType): Int {
        val declaration = type.declaration ?: return builder.const(MirType.I1, 1)
        return builder.call(program.typeTests.test(declaration), MirType.I1, value)
    }

    private fun castOrNull(value: Int, type: ErasedType): Int {
        val result = flow.join(Representation.REFERENCE)
        val isMatch = flow.split(isInstance(value, type))
        flow.jump(result, value)
        flow.enterFalse(isMatch)
        flow.jump(result, builder.nullRef())
        return flow.place(result)
    }

    private fun cast(value: Int, type: ErasedType): Int {
        val declaration = type.declaration ?: return value
        val done = flow.join()
        val isMatch = flow.split(isInstance(value, type))
        flow.jump(done)
        flow.enterFalse(isMatch)
        fail(value, declaration)
        flow.place(done)
        return value
    }

    private fun fail(value: Int, type: Declaration) {
        program.classes.needsNames = true
        val result = flow.split(builder.compare(IntPredicate.EQ, value, builder.nullRef()))
        flow.fail(program.throwers.of("NullPointerException"))
        flow.enterFalse(result)
        val name = builder.objectAddress(program.string(TypeName.of(type, program.resolver).text))
        val message = builder.call(program.runtime.castMessage, MirType.REF, value, name)
        flow.fail(program.throwers.withMessage("ClassCastException"), message)
    }

    private companion object {
        val IMPLICIT = setOf(TypeOperator.IMPLICIT_CAST, TypeOperator.IMPLICIT_NOTNULL, TypeOperator.IMPLICIT_COERCION_TO_UNIT)
    }
}
