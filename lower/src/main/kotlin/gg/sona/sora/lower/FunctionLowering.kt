package gg.sona.sora.lower

import gg.sona.sora.klib.ConstKind
import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.TypeOperator
import gg.sona.sora.klib.VariableFlags
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class FunctionLowering(
    private val program: ProgramLowering,
    private val source: SourceFile,
    target: MirFunction,
    private val result: Representation,
) {
    private val tree = IrTree()
    private val builder = MirBuilder(target)
    private val heap = HeapEmitter(builder, program.runtime)
    private val flow = Flow(builder, heap)
    private val coercion = Coercion(program, builder, heap)
    private val calls = CallLowering(program, this, source, builder, flow)
    private val control = ControlLowering(this, tree, flow)
    private val locals = HashMap<Int, Local>()

    fun lowerBody(function: Declaration, signature: Signature) {
        flow.start()
        function.parameters.forEachIndexed { index, parameter ->
            locals[function.tree[parameter, Slot.SYMBOL]] = Local(builder.parameter(index), isMutable = false, signature.parameters[index])
        }
        val body = source.file.statementBody(function[Slot.BODY], function[Slot.START_OFFSET], IrDecoder(tree))
        if (tree.kind(body) != NodeKind.BLOCK_BODY) throw UnsupportedFeatureException("Generated body of ${function.name}")
        tree.forEachChild(body, Slot.STATEMENTS, ::lowerStatement)
        finish()
    }

    fun lowerIntrinsic(kind: String, signature: Signature) {
        flow.start()
        returnValue(calls.intrinsic(kind, IntArray(signature.parameters.size, builder::parameter), signature))
    }

    fun lowerBridge(callee: Int, signature: Signature, actual: Signature) {
        flow.start()
        val arguments = IntArray(signature.parameters.size) {
            coerce(builder.parameter(it), signature.parameters[it], actual.parameters[it])
        }
        val value = calls.invoke(callee, actual, arguments)
        if (flow.isReachable) returnValue(coerce(value, actual.result, signature.result))
    }

    fun representation(node: Int): Representation = program.types.representation(source, tree[node, Slot.TYPE])

    fun coerce(value: Int, from: Representation, to: Representation): Int =
        if (flow.isReachable) coercion.coerce(value, from, to) else Flow.NONE

    fun lower(node: Int, expected: Representation): Int = coerce(lower(node), representation(node), expected)

    fun returnValue(value: Int) {
        if (!flow.isReachable) return
        if (value == Flow.NONE) builder.ret() else builder.ret(value)
        flow.stop()
    }

    fun returnFrom(node: Int) = returnValue(lower(node, result))

    fun lowerStatement(node: Int) {
        if (!flow.isReachable) return
        when (tree.kind(node)) {
            NodeKind.VARIABLE -> declare(node)
            NodeKind.FUNCTION, NodeKind.CLASS, NodeKind.LOCAL_DELEGATED_PROPERTY -> throw UnsupportedFeatureException("Local ${tree.kind(node)}")
            else -> lower(node)
        }
    }

    private fun lower(node: Int): Int {
        if (!flow.isReachable) return Flow.NONE
        return when (val kind = tree.kind(node)) {
            NodeKind.CONST -> constant(node)
            NodeKind.CALL -> calls.lower(tree, node)
            NodeKind.STRING_CONCATENATION -> calls.concatenate(tree, node)
            NodeKind.GET_VALUE -> read(node)
            NodeKind.SET_VALUE -> write(node)
            NodeKind.GET_OBJECT -> if (representation(node) == Representation.UNIT) Flow.NONE else throw UnsupportedFeatureException("Object access")
            NodeKind.TYPE_OPERATOR -> convert(node)
            NodeKind.BLOCK, NodeKind.COMPOSITE, NodeKind.INLINED_FUNCTION_BLOCK -> control.block(node)
            NodeKind.RETURNABLE_BLOCK, NodeKind.WHEN, NodeKind.WHILE, NodeKind.DO_WHILE, NodeKind.BREAK, NodeKind.CONTINUE, NodeKind.RETURN ->
                control.lower(node)
            else -> throw UnsupportedFeatureException("$kind in ${source.packageName.ifEmpty { "the root package" }}")
        }
    }

    private fun constant(node: Int): Int = when (ConstKind.entries[tree[node, Slot.CONST_KIND]]) {
        ConstKind.NULL -> builder.nullRef()
        ConstKind.STRING -> builder.objectAddress(program.string(source.string(tree[node, Slot.CONST_LOW])))
        else -> builder.const(representation(node).type, tree.long(node, Slot.CONST_LOW))
    }

    private fun declare(node: Int) {
        val representation = representation(node)
        val initial = tree[node, Slot.INITIAL_VALUE]
        val value = if (initial == IrTree.NONE) Flow.NONE else lower(initial, representation)
        if (!flow.isReachable) return
        val isMutable = VariableFlags(tree[node, Slot.FLAGS]).isVar || initial == IrTree.NONE
        val storage = if (isMutable) flow.declare(value, representation) else value
        locals[tree[node, Slot.SYMBOL]] = Local(storage, isMutable, representation)
    }

    private fun local(node: Int): Local =
        locals[tree[node, Slot.SYMBOL]] ?: throw UnsupportedFeatureException("Captured or implicit variable")

    private fun read(node: Int): Int {
        val local = local(node)
        return coerce(if (local.isMutable) flow.read(local.value) else local.value, local.representation, representation(node))
    }

    private fun write(node: Int): Int {
        val local = local(node)
        val value = lower(tree[node, Slot.VALUE], local.representation)
        if (flow.isReachable) flow.write(local.value, value)
        return Flow.NONE
    }

    private fun convert(node: Int): Int = when (val operator = TypeOperator.entries[tree[node, Slot.OPERATOR]]) {
        TypeOperator.IMPLICIT_CAST, TypeOperator.IMPLICIT_NOTNULL, TypeOperator.IMPLICIT_COERCION_TO_UNIT ->
            lower(tree[node, Slot.VALUE], representation(node))
        TypeOperator.INSTANCEOF, TypeOperator.NOT_INSTANCEOF -> {
            val value = lower(tree[node, Slot.VALUE], Representation.REFERENCE)
            if (flow.isReachable) testType(node, value, isNegated = operator == TypeOperator.NOT_INSTANCEOF) else Flow.NONE
        }
        else -> throw UnsupportedFeatureException("Type operator $operator")
    }

    private fun testType(node: Int, value: Int, isNegated: Boolean): Int {
        val matches = TypeTest(program, source, builder, flow).isInstance(value, tree[node, Slot.OPERAND_TYPE])
        return if (isNegated) builder.binary(MirOp.XOR, matches, builder.const(MirType.I1, 1)) else matches
    }

    private fun finish() {
        if (!flow.isReachable) return
        if (result == Representation.UNIT) builder.ret() else builder.unreachable()
        flow.stop()
    }
}
