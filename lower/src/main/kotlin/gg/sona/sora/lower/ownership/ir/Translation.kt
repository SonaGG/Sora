package gg.sona.sora.lower.ownership.ir

import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.lower.Declaration
import gg.sona.sora.lower.LocalDeclarations
import gg.sona.sora.lower.Scope
import gg.sona.sora.lower.TraceName
import gg.sona.sora.lower.ownership.Capture
import gg.sona.sora.lower.ownership.Label
import gg.sona.sora.lower.ownership.Ownership
import gg.sona.sora.lower.ownership.Site
import gg.sona.sora.lower.ownership.Spot
import gg.sona.sora.lower.ownership.Step
import gg.sona.sora.lower.ownership.ValueType
import gg.sona.sora.lower.ownership.Variable

internal class Translation(val types: TypeFacts, val contracts: Contracts, val scope: Scope, function: Declaration, private val caller: Site? = null, private val closers: Closers? = null) {
    val tree = IrTree()
    val source = scope.source
    private val isForeign = source.library !== scope.root.source.library
    private val local = LocalDeclarations(scope, tree)
    private val variables = HashMap<Int, Variable>()
    private val hidden = HashMap<Int, List<Capture>>()
    private val labels = HashMap<Int, Label>()
    private val loops = HashMap<Int, Pair<Label, Label>>()
    private val lambdas = ArrayList<LambdaScope>()
    private var written = Place(source.lines, TraceName.of(function), caller, isForeign)
    private val places = arrayListOf(written)
    private val place: Place get() = places.last()
    var isRepeated = false
    val expressions = ExpressionTranslator(this)
    val calls = CallTranslator(this)
    val functions = FunctionTranslator(this)

    fun site(node: Int): Site = site(tree, node)

    fun site(tree: IrTree, node: Int): Site = place.site(tree[node, Slot.START_OFFSET])

    fun end(tree: IrTree, node: Int): Site = place.site(maxOf(tree[node, Slot.START_OFFSET], tree[node, Slot.END_OFFSET] - 1))

    fun <T> within(function: String, action: () -> T): T {
        val outer = written
        written = Place(source.lines, function, caller, isForeign)
        return within(written, action).also { written = outer }
    }

    fun <T> inlined(node: Int, action: () -> T): T {
        val symbol = tree[node, Slot.SYMBOL]
        val lines = source.lines(tree, node)
        if (symbol == IrTree.NONE) return within((places.firstOrNull { it.path == lines.path } ?: written).lambda(lines), action)
        val callee = resolve(node)
        val isLibrary = isForeign || callee?.source?.library !== scope.root.source.library
        val isTrusted = callee != null && contracts.isTrusted(callee) || isLibrary && place.isTrusted
        return within(Place(lines, TraceName.of(source.name(SymbolReference(symbol))), site(node), isLibrary, isTrusted), action)
    }

    private fun <T> within(inner: Place, action: () -> T): T {
        places.add(inner)
        return action().also { places.removeLast() }
    }

    fun type(node: Int): ValueType = types.of(scope, tree[node, Slot.TYPE])

    fun resolve(node: Int): Declaration? {
        val symbol = SymbolReference(tree[node, Slot.SYMBOL])
        local.declareFor(symbol)
        return types.resolve(scope, symbol)
    }

    fun declare(tree: IrTree, node: Int, name: String?, isMutable: Boolean = false, isOwner: Boolean = false): Variable {
        val type = types.of(scope, tree[node, Slot.TYPE])
        val variable = Variable(name, type, site(tree, node), isMutable, if (isOwner && !isRepeated) owner(tree, node, type) else null)
        variables[tree[node, Slot.SYMBOL]] = variable
        lambdas.lastOrNull()?.declare(variable)
        return variable
    }

    fun owner(tree: IrTree, node: Int, type: ValueType, place: Spot = Spot(source, tree[node, Slot.SYMBOL])): Spot? {
        if (closers == null) return null
        val closing = types.classOf(scope, tree[node, Slot.TYPE])?.let(contracts::closing) ?: return null
        return place.also { closers.owners[it] = Closer(closing, type.isNullable) }
    }

    fun slot(call: Int, node: Int): Variable {
        val type = type(node)
        val owner = if (isRepeated || type.ownership != Ownership.OWNED) null else owner(tree, node, type, ClosingPlan.held(source, tree, call, node))
        return Variable(null, type, site(node), owner = owner)
    }

    fun constructed(constructor: Declaration, type: Declaration): Spot? {
        val closing = contracts.closing(type)?.takeUnless { it.isAbstract }
        if (closers == null || closing == null) return null
        return Spot(source, constructor[Slot.SYMBOL]).also { closers.owners[it] = Closer(closing, isNullable = false, isExact = true) }
    }

    fun spot(node: Int): Spot? = if (closers == null) null else ClosingPlan.spot(source, tree, node)

    fun isReplaceable(node: Int, field: Declaration): Boolean {
        if (closers == null || field.field.isStatic) return false
        val closing = types.classOf(field.scope, field[Slot.TYPE])?.let(contracts::closing) ?: return false
        closers.fields[ClosingPlan.spot(source, tree, node)] = Closer(closing, isNullable = true)
        return true
    }

    fun alias(symbol: Int, variable: Variable) {
        variables[symbol] = variable
    }

    fun read(symbol: Int, site: Site): Variable? {
        val variable = variables[symbol] ?: return null
        for (lambda in lambdas.asReversed()) if (!lambda.read(variable, site)) break
        return variable
    }

    fun declared(symbol: Int): Variable? = variables[symbol]

    fun hide(symbol: Int, captures: List<Capture>) {
        hidden[symbol] = captures
    }

    fun readHidden(symbol: Int, site: Site) {
        for (capture in hidden[symbol].orEmpty()) for (lambda in lambdas.asReversed()) if (!lambda.read(capture.variable, site, isHidden = true)) break
    }

    fun label(symbol: Int): Label = labels.getOrPut(symbol, ::Label)

    fun loop(id: Int): Pair<Label, Label> = loops.getOrPut(id) { Label() to Label() }

    fun <T> lambda(action: (LambdaScope) -> T): T {
        val inner = LambdaScope()
        lambdas.add(inner)
        return action(inner).also { lambdas.removeLast() }
    }

    fun statements(function: Declaration): Step = statements(function[Slot.BODY], function[Slot.START_OFFSET])

    fun statements(body: Int, start: Int): Step = expressions.translate(local.add(source.file.statementBody(body, start, IrDecoder(tree))))

    fun initializer(body: Int, start: Int): Step = expressions.translate(local.add(source.file.expressionBody(body, start, IrDecoder(tree))))

    fun name(tree: IrTree, node: Int): String = source.string(tree[node, Slot.NAME])
}
