package gg.sona.sora.lower

import gg.sona.sora.klib.ChildSlots
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.VariableFlags

internal class SharedVariables(private val program: ProgramLowering) {
    private val symbols = HashSet<Pair<SourceFile, Int>>()

    val type: ClassInfo by lazy { program.classes.of(program.resolver.classNamed("kotlin.internal", "SharedVariableBox")) }

    val element: FieldSlot by lazy { program.shapes.of(type.supertypes.single()).own.single() }

    fun contains(source: SourceFile, symbol: Int): Boolean = symbols.isNotEmpty() && source to symbol in symbols

    fun find(source: SourceFile, tree: IrTree, body: Int) = visit(source, tree, body, HashMap(), 0)

    private fun visit(source: SourceFile, tree: IrTree, node: Int, depths: HashMap<Int, Int>, depth: Int) {
        val kind = tree.kind(node)
        when (kind) {
            NodeKind.VARIABLE -> if (VariableFlags(tree[node, Slot.FLAGS]).isVar) depths[tree[node, Slot.SYMBOL]] = depth
            NodeKind.GET_VALUE, NodeKind.SET_VALUE -> {
                val symbol = tree[node, Slot.SYMBOL]
                if (depths.getOrDefault(symbol, depth) < depth) symbols.add(source to symbol)
            }
            else -> Unit
        }
        val inner = if (kind == NodeKind.FUNCTION || kind == NodeKind.CLASS) depth + 1 else depth
        for (slot in ChildSlots.of(kind)) tree.forEachChild(node, slot) { visit(source, tree, it, depths, inner) }
        Bodies.decode(source, tree, node)?.let { visit(source, tree, it, depths, inner) }
    }
}
