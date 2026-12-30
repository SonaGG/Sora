package gg.sona.sora.lower

import gg.sona.sora.klib.ChildSlots
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.ParameterFlags
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.klib.TypeOperator

internal class NameInlining(private val program: ProgramLowering, private val inventor: NameInventor) {
    private val opened = HashSet<Declaration>()
    private val plainness = InlinePlainness(this)

    fun call(code: NamedCode, node: Int, path: NamePath): Boolean {
        val tree = code.tree
        val receiver = tree[node, Slot.ARGUMENTS]
        if (receiver != IrTree.NONE) passed(code, receiver)?.takeIf { isInvocation(code, node) }?.let { lambda ->
            invoke(code, node, lambda, path)
            return true
        }
        val callee = callee(code, node) ?: return false
        if (!opened.add(callee)) return false
        expand(code, node, callee, path)
        opened.remove(callee)
        return true
    }

    private fun invoke(code: NamedCode, node: Int, lambda: NamedLambda, path: NamePath) {
        var isReceiver = true
        code.tree.forEachChild(node, Slot.ARGUMENTS) { argument ->
            if (!isReceiver) inventor.visit(code, argument, path)
            isReceiver = false
        }
        lambda.code.body(invoked(lambda.code.tree, lambda.node)) { inventor.visit(this, it, path) }
    }

    private fun expand(code: NamedCode, node: Int, callee: Declaration, path: NamePath) {
        val tree = code.tree
        val names = code.names.sites.getOrPut(InlineSite.of(tree, node), ::LocalNames)
        val arguments = buildList { tree.forEachChild(node, Slot.ARGUMENTS, ::add) }
        val lambdas = LinkedHashMap<Int, NamedLambda>()
        val missing = ArrayList<Int>()
        val evaluated = ArrayList<Int>()
        callee.parameters.forEachIndexed { index, parameter ->
            val argument = arguments.getOrNull(index)?.takeIf { tree.kind(it) != NodeKind.MISSING }
            val lambda = if (argument != null && accepts(callee, parameter)) lambda(code, argument) else null
            when {
                argument == null -> missing.add(parameter)
                lambda == null -> evaluated.add(argument)
                else -> {
                    lambdas[callee.tree[parameter, Slot.SYMBOL]] = lambda
                    if (lambda.code === code) tree.forEachChild(lambda.node, Slot.ARGUMENTS, evaluated::add)
                }
            }
        }
        for (lambda in lambdas.values) if (lambda.code === code) release(code, invoked(tree, lambda.node), path)
        for (argument in evaluated) inventor.visit(code, argument, path)
        val target = NamedCode(callee.source, callee.tree, names, lambdas)
        for (parameter in missing) {
            val name = callee.source.string(callee.tree[parameter, Slot.NAME])
            target.body(parameter) { default(lambdas, parameter, callee, this, it, path.append(name, isVariable = true)) }
        }
        val inner = if (path.isInlined) path else path.inlined(callee.simpleName)
        if (plainness.of(callee)) {
            for (lambda in lambdas.values) lambda.code.body(invoked(lambda.code.tree, lambda.node)) { inventor.visit(this, it, inner) }
            return
        }
        NamedCode(callee.source, callee.tree, names, lambdas).body(callee.node) { inventor.visit(this, it, inner) }
    }

    private fun default(lambdas: MutableMap<Int, NamedLambda>, parameter: Int, callee: Declaration, code: NamedCode, node: Int, path: NamePath) {
        val lambda = if (accepts(callee, parameter)) lambda(code, node) else null
        if (lambda == null) inventor.visit(code, node, path) else lambdas[callee.tree[parameter, Slot.SYMBOL]] = lambda
    }

    private fun release(code: NamedCode, node: Int, path: NamePath) {
        if (code.source.library.sharesVariables) return
        code.body(node) { releaseChildren(this, it, path) }
    }

    private fun releaseChildren(code: NamedCode, node: Int, path: NamePath) {
        when (code.tree.kind(node)) {
            NodeKind.CLASS, NodeKind.FUNCTION -> inventor.release(code, node, path)
            NodeKind.RICH_FUNCTION_REFERENCE, NodeKind.RICH_PROPERTY_REFERENCE -> {
                code.tree.forEachChild(node, Slot.ARGUMENTS) { releaseChildren(code, it, path) }
                release(code, invoked(code.tree, node), path)
            }
            else -> for (slot in ChildSlots.of(code.tree.kind(node))) code.tree.forEachChild(node, slot) { releaseChildren(code, it, path) }
        }
    }

    fun callee(code: NamedCode, node: Int): Declaration? {
        val callee = program.resolver.declared(code.source.scope, SymbolReference(code.tree[node, Slot.SYMBOL])) ?: return null
        return callee.takeIf { it.kind == NodeKind.FUNCTION && !it.isSynthetic && it.function.isInline && it[Slot.BODY] != IrTree.NONE }
    }

    fun accepts(callee: Declaration, parameter: Int): Boolean {
        if (ParameterFlags(callee.tree[parameter, Slot.FLAGS]).isNoinline) return false
        return program.types.className(callee.scope, callee.tree[parameter, Slot.TYPE])?.let(FunctionInterfaces::isInterface) == true
    }

    fun isInvocation(code: NamedCode, node: Int): Boolean =
        code.source.name(SymbolReference(code.tree[node, Slot.SYMBOL])).let { it.endsWith(INVOKE) && FunctionInterfaces.isInterface(it) }

    private fun lambda(code: NamedCode, node: Int): NamedLambda? {
        val tree = code.tree
        val expression = withoutCasts(tree, node)
        if (InlineLambda.isLambda(tree, expression)) return NamedLambda(code, expression)
        return passed(code, expression)
    }

    private fun passed(code: NamedCode, node: Int): NamedLambda? {
        val expression = withoutCasts(code.tree, node)
        return if (code.tree.kind(expression) == NodeKind.GET_VALUE) code.lambdas[code.tree[expression, Slot.SYMBOL]] else null
    }

    private fun withoutCasts(tree: IrTree, node: Int): Int {
        val isCast = tree.kind(node) == NodeKind.TYPE_OPERATOR && tree[node, Slot.OPERATOR] == TypeOperator.IMPLICIT_CAST.ordinal
        return if (isCast) withoutCasts(tree, tree[node, Slot.VALUE]) else node
    }

    private fun invoked(tree: IrTree, node: Int): Int = InlineLambda.invoked(tree, node)

    private companion object {
        const val INVOKE = ".invoke"
    }
}
