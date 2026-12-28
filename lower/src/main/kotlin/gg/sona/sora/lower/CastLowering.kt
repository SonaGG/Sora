package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.TypeOperator
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class CastLowering(
    private val program: ProgramLowering,
    private val function: FunctionLowering,
    private val source: SourceFile,
    private val builder: MirBuilder,
    private val flow: Flow,
) {
    fun lower(tree: IrTree, node: Int): Int {
        val operator = TypeOperator.entries[tree[node, Slot.OPERATOR]]
        if (operator in IMPLICIT) return function.lower(tree[node, Slot.VALUE], function.representation(node))
        val value = function.lower(tree[node, Slot.VALUE], Representation.REFERENCE)
        if (!flow.isReachable) return Flow.NONE
        val type = program.types.erased(source, tree[node, Slot.OPERAND_TYPE])
        return when (operator) {
            TypeOperator.INSTANCEOF -> isInstance(value, type)
            TypeOperator.NOT_INSTANCEOF -> builder.binary(MirOp.XOR, isInstance(value, type), builder.const(MirType.I1, 1))
            TypeOperator.SAFE_CAST -> castOrNull(value, type)
            TypeOperator.CAST -> function.coerce(cast(value, type), Representation.REFERENCE, function.representation(node))
            else -> throw UnsupportedFeatureException("Type operator $operator")
        }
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
        program.classes.needsNames = true
        builder.call(program.runtime.castFailed, MirType.VOID, value, builder.objectAddress(program.string(declaration.dottedName)))
        builder.unreachable()
        flow.stop()
        flow.place(done)
        return value
    }

    private companion object {
        val IMPLICIT = setOf(TypeOperator.IMPLICIT_CAST, TypeOperator.IMPLICIT_NOTNULL, TypeOperator.IMPLICIT_COERCION_TO_UNIT)
    }
}
