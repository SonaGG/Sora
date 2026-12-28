package gg.sona.sora.lower

import gg.sona.sora.klib.ConstKind
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.TypeOperator

internal class ForeignCallLowering(private val context: LoweringContext, private val function: FunctionLowering) {
    private val program = context.program
    private val tree = context.tree
    private val builder = context.builder
    private val flow = context.flow
    private val conversions = ForeignConversions(context, function)

    fun lower(node: Int, callee: Declaration, symbol: String): Int {
        val nodes = context.children(node, Slot.ARGUMENTS)
        val arguments = ArrayList<ForeignArgument>()
        callee.parameters.forEachIndexed { index, parameter ->
            if (callee.tree[parameter, Slot.VARARG_ELEMENT_TYPE] != IrTree.NONE) {
                if (!lowerVariadic(nodes.getOrNull(index), arguments)) return Flow.NONE
            } else {
                arguments.add(argument(nodes[index], program.foreignTypes.ofParameter(callee, parameter)) ?: return Flow.NONE)
            }
        }
        val result = program.foreignTypes.of(callee.scope, callee[Slot.TYPE])
        return function.coerce(call(callee, symbol, arguments, result), result.managed, function.representation(node))
    }

    fun lowerBody(callee: Declaration, symbol: String, signature: Signature) {
        val arguments = callee.parameters.mapIndexed { index, parameter ->
            if (callee.tree[parameter, Slot.VARARG_ELEMENT_TYPE] != IrTree.NONE) throw UnsupportedFeatureException("Reference to a variadic C function")
            ForeignArgument(program.foreignTypes.ofParameter(callee, parameter), builder.parameter(index), signature.parameters[index])
        }
        val result = program.foreignTypes.of(callee.scope, callee[Slot.TYPE])
        function.returnValue(function.coerce(call(callee, symbol, arguments, result), result.managed, signature.result))
    }

    private fun argument(node: Int, type: ForeignType, isVariadic: Boolean = false): ForeignArgument? {
        val actual = function.representation(node)
        val isPointer = type.kind == ForeignKind.REFERENCE && actual.kind == ValueKind.POINTER
        val representation = if (isPointer) actual else type.managed
        val value = function.lower(node, representation)
        return if (flow.isReachable) ForeignArgument(type, value, representation, isVariadic) else null
    }

    private fun lowerVariadic(node: Int?, arguments: MutableList<ForeignArgument>): Boolean {
        if (node == null || tree.kind(node) == NodeKind.MISSING) return true
        for (element in context.children(node, Slot.ELEMENTS)) {
            if (tree.kind(element) == NodeKind.SPREAD) {
                if (!lowerVariadic(spreadElements(element), arguments)) return false
                continue
            }
            val expression = withoutCasts(element)
            arguments.add(argument(expression, variadicType(expression), isVariadic = true) ?: return false)
        }
        return true
    }

    private fun spreadElements(spread: Int): Int {
        val array = withoutCasts(tree[spread, Slot.VALUE])
        val elements = if (tree.kind(array) == NodeKind.CALL) context.children(array, Slot.ARGUMENTS).singleOrNull() else null
        if (elements == null || tree.kind(elements) != NodeKind.VARARG) {
            throw UnsupportedFeatureException("Spread argument of a variadic C function")
        }
        return elements
    }

    private fun variadicType(node: Int): ForeignType = when {
        tree.kind(node) == NodeKind.CONST && !function.representation(node).isPrimitive && isNull(node) ->
            ForeignType(ForeignKind.REFERENCE, Representation.POINTER)
        program.types.className(context.scope, tree[node, Slot.TYPE]) == "kotlin/String" -> ForeignType(ForeignKind.TEXT, Representation.POINTER)
        else -> program.foreignTypes.of(context.scope, tree[node, Slot.TYPE])
    }

    private fun isNull(node: Int): Boolean = tree[node, Slot.CONST_KIND] == ConstKind.NULL.ordinal

    private fun withoutCasts(node: Int): Int {
        var expression = node
        while (tree.kind(expression) == NodeKind.TYPE_OPERATOR && tree[expression, Slot.OPERATOR] == TypeOperator.IMPLICIT_CAST.ordinal) {
            expression = tree[expression, Slot.VALUE]
        }
        return expression
    }

    private fun call(callee: Declaration, symbol: String, arguments: List<ForeignArgument>, result: ForeignType): Int =
        conversions.call(arguments, result) { type, values ->
            val target = program.foreignFunctions.of(symbol, callee.source.library, values.map(builder::type), type)
            builder.call(target, type, *values)
        }
}
