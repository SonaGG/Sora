package gg.sona.sora.lower

import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class AnnotationLowering(
    context: LoweringContext,
    private val function: FunctionLowering,
    private val calls: CallLowering,
    private val members: MemberLowering,
) {
    private val program = context.program
    private val builder = context.builder
    private val flow = context.flow
    private val equality = EqualityLowering(context)

    fun lower(type: Declaration, member: Declaration) {
        flow.start()
        when (member) {
            program.known.equals -> equals(type)
            program.known.hashCode -> function.returnValue(hashCode(type))
            else -> function.returnValue(describe(type))
        }
    }

    private fun equals(type: Declaration) {
        val other = builder.parameter(1)
        val result = flow.join(Representation.BOOLEAN)
        val isInstance = flow.split(function.casts.isInstance(other, Bounds(listOf(type), acceptsNull = false)))
        for (field in fields(type)) {
            val slot = program.shapes.of(type).slot(field)
            val isEqual = flow.split(compare(field, members.load(builder.parameter(0), slot), members.load(other, slot), slot.representation))
            val next = flow.join()
            flow.jump(next)
            flow.enterFalse(isEqual)
            flow.jump(result, builder.const(MirType.I1, 0))
            flow.place(next)
        }
        flow.jump(result, builder.const(MirType.I1, 1))
        flow.enterFalse(isInstance)
        flow.jump(result, builder.const(MirType.I1, 0))
        function.returnValue(flow.place(result))
    }

    private fun hashCode(type: Declaration): Int = fields(type).fold(builder.const(MirType.I32, 0)) { sum, field ->
        val name = builder.const(MirType.I32, (checkNotNull(field.parent).simpleName.hashCode() * NAME_FACTOR).toLong())
        builder.binary(MirOp.ADD, sum, builder.binary(MirOp.XOR, name, hash(field)))
    }

    private fun describe(type: Declaration): Int {
        val separators = listOf("@${type.dottedName}(") + List(fields(type).size) { ", " }
        val texts = fields(type).zip(separators) { field, separator ->
            val prefix = builder.objectAddress(program.string("$separator${checkNotNull(field.parent).simpleName}="))
            calls.concatenate(prefix, text(field))
        }
        val end = builder.objectAddress(program.string(if (texts.isEmpty()) "${separators.first()})" else ")"))
        return (texts + end).reduce(calls::concatenate)
    }

    private fun compare(field: Declaration, left: Int, right: Int, representation: Representation): Int {
        val array = arrayOf(field) ?: return equality.compare(left, right, representation)
        return call(program.known.contentEquals(array), left, right)
    }

    private fun hash(field: Declaration): Int {
        val value = load(field)
        val representation = program.types.ofField(field)
        arrayOf(field)?.let { return call(program.known.contentHashCode(it), value) }
        if (representation.isPrimitive) return call(program.known.hashCode(representation), value)
        return flow.call(program.dispatch.selector(program.known.hashCode).index, MirType.I32, value)
    }

    private fun text(field: Declaration): Int {
        val array = arrayOf(field)?.takeIf { ArrayType.of(it) != null } ?: return calls.text(load(field), program.types.ofField(field))
        return call(program.known.contentToString(array), load(field))
    }

    private fun load(field: Declaration): Int = members.load(builder.parameter(0), program.shapes.of(checkNotNull(field.owner)).slot(field))

    private fun call(callee: Declaration, vararg arguments: Int): Int = calls.invoke(program.function(callee), program.signature(callee), arguments)

    private fun arrayOf(field: Declaration): String? =
        program.types.className(field.scope, field[Slot.TYPE])?.takeIf { ArrayType.ofVararg(it) != null }

    private fun fields(type: Declaration): List<Declaration> = type.members.filter { it.kind == NodeKind.PROPERTY }.flatMap { it.members }
        .filter { it.kind == NodeKind.FIELD && !it.field.isStatic }

    private companion object {
        const val NAME_FACTOR = 127
    }
}
