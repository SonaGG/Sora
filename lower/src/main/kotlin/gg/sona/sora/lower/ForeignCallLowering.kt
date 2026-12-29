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
        val arguments = ForeignArguments(context, function).lower(node, callee) ?: return Flow.NONE
        val result = program.foreignTypes.ofResult(callee)
        return function.coerce(call(callee, symbol, arguments, result), result.managed, function.representation(node))
    }

    fun lowerBody(callee: Declaration, symbol: String, signature: Signature) {
        val arguments = callee.parameters.mapIndexed { index, parameter ->
            if (callee.tree[parameter, Slot.VARARG_ELEMENT_TYPE] != IrTree.NONE) throw UnsupportedFeatureException("Reference to a variadic C function")
            ForeignArgument(program.foreignTypes.ofParameter(callee, parameter), builder.parameter(index), signature.parameters[index])
        }
        val result = program.foreignTypes.ofResult(callee)
        function.returnValue(function.coerce(call(callee, symbol, arguments, result), result.managed, signature.result))
    }

    private fun call(callee: Declaration, symbol: String, arguments: List<ForeignArgument>, result: ForeignType): Int =
        conversions.call(arguments, result) { invocation ->
            val target = program.foreignFunctions.of(symbol, callee.source.library, invocation.values.map(builder::type), invocation.result)
            builder.call(target, invocation.result, *invocation.values)
        }
}
