package gg.sona.sora.lower

import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference

internal class LoweringContext(val program: ProgramLowering, val scope: Scope, val emission: Emission, name: String = emission.target.name) {
    val tree = IrTree()
    val unboxed = UnboxedVariables(this)
    var container: Declaration? = null
    var isOwning = false
    var lent: MutableList<Int>? = null
    private val declarations = LocalDeclarations(scope, tree)
    val builder = emission.builder
    val heap = emission.heap
    val flow = emission.flow
    val regions = emission.regions
    val source: SourceFile get() = scope.source

    fun parameter(index: Int): Int = emission.parameter(index)
    val trace = emission.target.sources?.let { SourceTrace(emission.target, it, program.module.symbols, source, name) }

    fun declare(function: Declaration) {
        val owner = function.owner
        val isHidden = function.kind == NodeKind.CONSTRUCTOR && owner != null && program.resolver.isSubclass(owner, program.known.throwable)
        trace?.declare(TraceName.of(function), function[Slot.START_OFFSET], isHidden)
    }

    inline fun <T> at(node: Int, action: () -> T): T {
        if (trace == null) return action()
        val outer = emission.target.location
        trace.enter(tree[node, Slot.START_OFFSET])
        return action().also { emission.target.location = outer }
    }

    fun reference(symbol: Int) = SymbolReference(symbol)

    fun symbol(node: Int) = reference(tree[node, Slot.SYMBOL])

    fun resolve(node: Int): Declaration {
        val symbol = symbol(node)
        declarations.declareFor(symbol)
        return program.resolver.resolve(scope, symbol)
    }

    fun statements(owner: Declaration): Int {
        val body = source.file.statementBody(owner[Slot.BODY], owner[Slot.START_OFFSET], IrDecoder(tree))
        program.sharedVariables.find(owner, tree, body)
        if (source.library.sharesVariables) unboxed.find(owner[Slot.BODY], body)
        return declarations.add(body)
    }

    fun initializer(owner: Declaration, node: Int = owner.node): Int {
        val body = source.file.expressionBody(owner.tree[node, Slot.INITIALIZER], owner.tree[node, Slot.START_OFFSET], IrDecoder(tree))
        if (!source.library.sharesVariables || owner.tree.kind(node) == NodeKind.VALUE_PARAMETER) program.sharedVariables.find(source, tree, body)
        if (source.library.sharesVariables) unboxed.find(owner.tree[node, Slot.INITIALIZER], body)
        return declarations.add(body)
    }

    fun takeOwning(): Boolean = isOwning.also { isOwning = false }

    fun takeLent(): MutableList<Int>? = lent.also { lent = null }

    fun children(node: Int, slot: Int): List<Int> = buildList { tree.forEachChild(node, slot, ::add) }
}
