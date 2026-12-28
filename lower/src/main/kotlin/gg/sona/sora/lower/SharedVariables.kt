package gg.sona.sora.lower

import gg.sona.sora.klib.ChildSlots
import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.ParameterFlags
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.klib.TypeOperator
import gg.sona.sora.klib.VariableFlags

internal class SharedVariables(private val program: ProgramLowering) {
    private val symbols = HashSet<Pair<SourceFile, Int>>()
    private val lateNames = HashMap<Pair<SourceFile, Int>, String>()
    private val visited = HashSet<Pair<SourceFile, Int>>()

    val type: ClassInfo by lazy { program.classes.of(program.resolver.classNamed("kotlin.internal", "SharedVariableBox")) }

    val element: FieldSlot by lazy { program.shapes.of(type.supertypes.single()).own.single() }

    fun contains(source: SourceFile, symbol: Int): Boolean = symbols.isNotEmpty() && source to symbol in symbols

    fun lateName(source: SourceFile, symbol: Int): String? = if (lateNames.isEmpty()) null else lateNames[source to symbol]

    fun find(source: SourceFile, tree: IrTree, body: Int) = visit(source, tree, body, HashMap(), 0)

    fun prepare(owner: Declaration) {
        if (owner.source.library.sharesVariables || owner[Slot.BODY] == IrTree.NONE) return
        val tree = IrTree()
        find(owner, tree, owner.source.file.statementBody(owner[Slot.BODY], owner[Slot.START_OFFSET], IrDecoder(tree)))
    }

    fun find(owner: Declaration, tree: IrTree, body: Int) {
        if (owner.source.library.sharesVariables || !visited.add(owner.source to owner[Slot.BODY])) return
        val depths = HashMap<Int, Int>()
        if (owner.kind != NodeKind.ANONYMOUS_INITIALIZER) for (parameter in owner.parameters) declare(owner.tree, parameter, depths, 0)
        visit(owner.source, tree, body, depths, 0)
    }

    private fun visit(source: SourceFile, tree: IrTree, node: Int, depths: HashMap<Int, Int>, depth: Int) {
        val kind = tree.kind(node)
        when (kind) {
            NodeKind.VARIABLE -> {
                declare(tree, node, depths, depth)
                val isLate = VariableFlags(tree[node, Slot.FLAGS]).isLateinit && !source.library.sharesVariables
                if (isLate) lateNames[source to tree[node, Slot.SYMBOL]] = source.string(tree[node, Slot.NAME])
            }
            NodeKind.CATCH -> return visit(source, tree, tree[node, Slot.VALUE], depths, depth)
            NodeKind.VALUE_PARAMETER -> declare(tree, node, depths, depth)
            NodeKind.GET_VALUE, NodeKind.SET_VALUE -> {
                val symbol = tree[node, Slot.SYMBOL]
                if (depths.getOrDefault(symbol, depth) < depth) symbols.add(source to symbol)
            }
            NodeKind.FUNCTION -> visited.add(source to tree[node, Slot.BODY])
            NodeKind.CALL, NodeKind.CONSTRUCTOR_CALL -> if (!source.library.sharesVariables) return visitCall(source, tree, node, depths, depth)
            else -> Unit
        }
        visitChildren(source, tree, node, depths, if (kind == NodeKind.FUNCTION || kind == NodeKind.CLASS) depth + 1 else depth)
    }

    private fun visitChildren(source: SourceFile, tree: IrTree, node: Int, depths: HashMap<Int, Int>, depth: Int) {
        for (slot in ChildSlots.of(tree.kind(node))) tree.forEachChild(node, slot) { visit(source, tree, it, depths, depth) }
        Bodies.decode(source, tree, node)?.let { visit(source, tree, it, depths, depth) }
    }

    private fun visitCall(source: SourceFile, tree: IrTree, node: Int, depths: HashMap<Int, Int>, depth: Int) {
        val callee = program.resolver.declared(source.scope, SymbolReference(tree[node, Slot.SYMBOL]))
        var index = 0
        tree.forEachChild(node, Slot.ARGUMENTS) { argument ->
            val lambda = withoutCasts(tree, argument)
            if (tree.kind(lambda) == NodeKind.RICH_FUNCTION_REFERENCE && callee != null && inlines(callee, index)) {
                val function = tree[lambda, Slot.INVOKE_FUNCTION]
                tree.forEachChild(lambda, Slot.ARGUMENTS) { visit(source, tree, it, depths, depth) }
                visited.add(source to tree[function, Slot.BODY])
                visitChildren(source, tree, function, depths, depth)
            } else {
                visit(source, tree, argument, depths, depth)
            }
            index++
        }
    }

    private fun inlines(callee: Declaration, index: Int): Boolean {
        if (callee.kind == NodeKind.CONSTRUCTOR) return callee.owner?.let { ArrayType.of(it.name) } != null
        val parameter = callee.parameters.getOrNull(index) ?: return false
        val flags = ParameterFlags(callee.tree[parameter, Slot.FLAGS])
        if (!callee.function.isInline || callee[Slot.BODY] == IrTree.NONE || flags.isNoinline || flags.isCrossinline) return false
        return program.types.className(callee.scope, callee.tree[parameter, Slot.TYPE])?.let(FunctionInterfaces::isInterface) == true
    }

    private fun withoutCasts(tree: IrTree, node: Int): Int {
        val isCast = tree.kind(node) == NodeKind.TYPE_OPERATOR && tree[node, Slot.OPERATOR] == TypeOperator.IMPLICIT_CAST.ordinal
        return if (isCast) withoutCasts(tree, tree[node, Slot.VALUE]) else node
    }

    private fun declare(tree: IrTree, node: Int, depths: HashMap<Int, Int>, depth: Int) {
        val flags = tree[node, Slot.FLAGS]
        val isMutable = when (tree.kind(node)) {
            NodeKind.VARIABLE -> VariableFlags(flags).isVar || tree[node, Slot.INITIAL_VALUE] == IrTree.NONE
            else -> ParameterFlags(flags).isAssignable
        }
        if (isMutable) depths[tree[node, Slot.SYMBOL]] = depth
    }
}
