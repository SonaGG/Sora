package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.ParameterFlags
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.TypeOperator
import gg.sona.sora.klib.TypeParameterFlags

internal class InlineLowering(private val context: LoweringContext, private val function: FunctionLowering) {
    private val program = context.program
    private val tree = context.tree
    private val builder = context.builder
    private val flow = context.flow

    fun accepts(node: Int, callee: Declaration): Boolean {
        if (callee.isSynthetic || !callee.function.isInline || callee[Slot.BODY] == IrTree.NONE) return false
        if (callee.isReified) return true
        val arguments = context.children(node, Slot.ARGUMENTS)
        return callee.parameters.withIndex().any { (index, parameter) ->
            acceptsLambda(callee, parameter) && (isMissing(arguments, index) || isLambda(arguments[index]))
        }
    }

    fun lower(node: Int, callee: Declaration, expected: Representation): Int {
        val scope = Scope(callee.source, typeArguments(node, callee), context.emission.target, context.scope, InlineSite.of(tree, node))
        val nodes = context.children(node, Slot.ARGUMENTS)
        val passed = PassedValues(function.closings, node)
        val provided = callee.parameters.mapIndexedNotNull { index, parameter ->
            if (isMissing(nodes, index)) return@mapIndexedNotNull null
            argument(callee, parameter, nodes[index], scope, passed) ?: return Flow.NONE.also { passed.finish() }
        }
        passed.finish()
        val result = program.types.representation(scope, callee[Slot.TYPE])
        val inner = LoweringContext(program, scope, context.emission, callee.name)
        inner.container = callee
        val body = FunctionLowering(inner, result)
        body.enterInline(callee, provided)
        val missing = callee.parameters.filterIndexed { index, _ -> isMissing(nodes, index) }
        for (parameter in missing) {
            val argument = body.inlining.default(callee, parameter, scope) ?: return Flow.NONE
            body.bind(callee, argument)
        }
        val value = body.lowerInline(callee, result)
        return function.casts.refine(value, result, { program.bounds.of(scope, callee[Slot.TYPE], callee) }, node, expected)
    }

    fun lambdaCalled(node: Int): InlineLambda? {
        val receiver = tree[node, Slot.ARGUMENTS]
        if (receiver == IrTree.NONE) return null
        return passedLambda(receiver)
    }

    fun invoke(node: Int, lambda: InlineLambda): Int {
        val arguments = context.children(node, Slot.ARGUMENTS).drop(1)
        val values = IntArray(arguments.size) { index ->
            val representation = function.representation(arguments[index])
            val value = function.lower(arguments[index], representation)
            if (!flow.isReachable) return Flow.NONE
            if (program.checksCasts && representation == Representation.REFERENCE) {
                function.casts.check(value, function.casts.bounds(arguments[index]), lambda.bounds(index), acceptsNull = !lambda.types[index].isPrimitive)
            }
            function.coerce(value, representation, lambda.types[index])
        }
        return function.coerce(lambda.invoke(values), lambda.result, function.representation(node))
    }

    private fun default(callee: Declaration, parameter: Int, scope: Scope): InlineArgument? {
        if (callee.tree[parameter, Slot.INITIALIZER] != IrTree.NONE) {
            return argument(callee, parameter, context.initializer(callee, parameter), scope)
        }
        val type = checkNotNull(ArrayType.ofVararg(program.types.className(scope, callee.tree[parameter, Slot.TYPE]))) { "Omitted argument" }
        return InlineArgument(parameter, builder.objectAddress(program.arrays.empty(type)), Representation.REFERENCE)
    }

    private fun argument(callee: Declaration, parameter: Int, node: Int, scope: Scope, passed: PassedValues? = null): InlineArgument? {
        val lambda = if (acceptsLambda(callee, parameter)) lambda(node, program.manual?.lends(callee, parameter) == true) else null
        if (lambda != null) return InlineArgument(parameter, Flow.NONE, Representation.REFERENCE, lambda).takeIf { flow.isReachable }
        val representation = program.types.stored(scope, callee.tree[parameter, Slot.TYPE])
        val value = passed?.lower(node, representation) { function.lower(node, representation) } ?: function.lower(node, representation)
        return InlineArgument(parameter, value, representation).takeIf { flow.isReachable }
    }

    fun lambda(node: Int, isLent: Boolean = false): InlineLambda? {
        val expression = withoutCasts(node)
        if (!InlineLambda.isLambda(tree, expression)) return passedLambda(expression)
        val invoked = context.scope.declare(tree, InlineLambda.invoked(tree, expression))
        val bound = ArrayList<InlineArgument>()
        for ((index, argument) in context.children(expression, Slot.ARGUMENTS).withIndex()) {
            bound += argument(invoked, invoked.parameters[index], argument, context.scope) ?: break
        }
        return InlineLambda(function, context, expression, invoked, bound, isLent)
    }

    private fun isLambda(node: Int): Boolean {
        val expression = withoutCasts(node)
        return InlineLambda.isLambda(tree, expression) || passedLambda(expression) != null
    }

    private fun passedLambda(node: Int): InlineLambda? {
        val expression = withoutCasts(node)
        return if (tree.kind(expression) == NodeKind.GET_VALUE) function.lambda(tree[expression, Slot.SYMBOL]) else null
    }

    private fun withoutCasts(node: Int): Int {
        var expression = node
        while (tree.kind(expression) == NodeKind.TYPE_OPERATOR && tree[expression, Slot.OPERATOR] == TypeOperator.IMPLICIT_CAST.ordinal) {
            expression = tree[expression, Slot.VALUE]
        }
        return expression
    }

    private fun acceptsLambda(callee: Declaration, parameter: Int): Boolean {
        if (ParameterFlags(callee.tree[parameter, Slot.FLAGS]).isNoinline) return false
        val name = program.types.className(callee.scope, callee.tree[parameter, Slot.TYPE]) ?: return false
        return FunctionInterfaces.isInterface(name)
    }

    private fun isMissing(arguments: List<Int>, index: Int): Boolean = index >= arguments.size || tree.kind(arguments[index]) == NodeKind.MISSING

    private fun typeArguments(node: Int, callee: Declaration): Map<Int, TypeArgument> {
        val inference = TypeInference(context.scope, context.container)
        return callee.typeParameters.withIndex().associate { (index, parameter) ->
            val isReified = TypeParameterFlags(callee.tree[parameter, Slot.FLAGS]).isReified
            callee.tree[parameter, Slot.SYMBOL] to inference.argument(tree, node, callee, index, isReified)
        }
    }
}
