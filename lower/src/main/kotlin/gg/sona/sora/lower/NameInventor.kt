package gg.sona.sora.lower

import gg.sona.sora.klib.ChildSlots
import gg.sona.sora.klib.FieldFlags
import gg.sona.sora.klib.FunctionFlags
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.PropertyFlags
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolKind
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.klib.TypeOperator

internal class NameInventor(private val program: ProgramLowering, private val source: SourceFile, private var references: Int = 0) {
    private val inlining = NameInlining(program, this)
    private val counts = HashMap<String, Int>()
    private val converted = HashMap<Declaration, String>()
    private val functions = HashMap<Pair<SourceFile, Int>, String>()
    private var container = ""

    var delegateReferences = 0
        private set

    val names = LocalNames()

    fun run() {
        for (position in 0..<source.file.declarationCount) {
            val declaration = source.declaration(position)
            container = if (declaration.kind == NodeKind.CLASS) declaration.simpleName else ""
            visit(NamedCode(source, declaration.tree, names), declaration.node, NamePath.ROOT)
        }
    }

    fun containerOfConversion(type: Declaration): String = converted[type].orEmpty()

    fun visit(code: NamedCode, node: Int, path: NamePath) {
        val tree = code.tree
        when (tree.kind(node)) {
            NodeKind.CLASS -> type(code, node, path)
            NodeKind.CONSTRUCTOR -> body(code, node, path.local())
            NodeKind.FUNCTION -> if (tree[node, Slot.SYMBOL] !in code.names.names) function(code, node, path)
            NodeKind.PROPERTY -> property(code, node, path)
            NodeKind.ENUM_ENTRY -> enumEntry(code, node, path.local())
            NodeKind.FIELD -> code.body(node) { visit(this, it, path.local()) }
            NodeKind.VARIABLE -> variable(code, node, path)
            NodeKind.LOCAL_DELEGATED_PROPERTY -> localProperty(code, node, path)
            NodeKind.INSTANCE_INITIALIZER_CALL -> code.instance?.let { initializers(it, code.type, path) }
            NodeKind.RICH_FUNCTION_REFERENCE -> functionReference(code, node, path)
            NodeKind.RICH_PROPERTY_REFERENCE -> propertyReference(code, node, path)
            NodeKind.INLINED_FUNCTION_BLOCK -> inlined(code, node, path)
            NodeKind.GET_VALUE -> code.lambdas[tree[node, Slot.SYMBOL]]?.let { visit(it.code, it.node, path) }
            NodeKind.CALL -> if (!inlining.call(code, node, path)) children(code, node, path)
            NodeKind.TYPE_OPERATOR -> {
                if (tree[node, Slot.OPERATOR] == TypeOperator.SAM_CONVERSION.ordinal) convert(code, node)
                children(code, node, path)
            }
            NodeKind.DO_WHILE -> {
                tree.forEachChild(node, Slot.LOOP_BODY) { visit(code, it, path) }
                tree.forEachChild(node, Slot.CONDITION) { visit(code, it, path) }
            }
            else -> children(code, node, path)
        }
    }

    fun release(code: NamedCode, node: Int, path: NamePath) {
        visit(code, node, path)
        code.names.names.putIfAbsent(code.tree[node, Slot.SYMBOL], path.text)
    }

    fun children(code: NamedCode, node: Int, path: NamePath) {
        for (slot in ChildSlots.of(code.tree.kind(node))) code.tree.forEachChild(node, slot) { visit(code, it, path) }
    }

    private fun type(code: NamedCode, node: Int, path: NamePath) {
        val tree = code.tree
        val symbol = tree[node, Slot.SYMBOL]
        if (symbol in code.names.names) return
        val inner = named(path, code.name(node))
        if (path.isLocal) code.names.names[symbol] = inner.text
        val within = code.within(node)
        var isPrimary = false
        tree.forEachChild(node, Slot.DECLARATIONS) { member ->
            val kind = tree.kind(member)
            isPrimary = isPrimary || kind == NodeKind.CONSTRUCTOR && FunctionFlags(tree[member, Slot.FLAGS]).isPrimary
            when {
                kind == NodeKind.ANONYMOUS_INITIALIZER -> Unit
                kind == NodeKind.CONSTRUCTOR && !FunctionFlags(tree[member, Slot.FLAGS]).isPrimary -> visit(code, member, inner)
                else -> visit(within, member, inner)
            }
        }
        if (!isPrimary) initializers(code, node, inner.append("\$INITIALIZER").local())
    }

    private fun initializers(code: NamedCode, type: Int, path: NamePath) {
        val tree = code.tree
        tree.forEachChild(type, Slot.DECLARATIONS) { member ->
            val initialized = when (tree.kind(member)) {
                NodeKind.PROPERTY -> tree[member, Slot.BACKING_FIELD]
                NodeKind.FIELD, NodeKind.ANONYMOUS_INITIALIZER -> member
                else -> IrTree.NONE
            }
            if (initialized != IrTree.NONE && !isStatic(tree, initialized)) code.body(initialized) { visit(this, it, path) }
        }
    }

    private fun isStatic(tree: IrTree, node: Int): Boolean = tree.kind(node) == NodeKind.FIELD && FieldFlags(tree[node, Slot.FLAGS]).isStatic

    private fun function(code: NamedCode, node: Int, path: NamePath) {
        val name = code.name(node)
        functions[code.source to code.tree[node, Slot.SYMBOL]] = name
        val isNumbered = code.tree[node, Slot.BODY] != IrTree.NONE && FunctionFlags(code.tree[node, Slot.FLAGS]).isSuspend && code.origin(node) != LAMBDA
        if (isNumbered) number(path.append(name))
        body(code, node, named(path, name).local())
    }

    private fun body(code: NamedCode, node: Int, path: NamePath) {
        code.tree.forEachChild(node, Slot.PARAMETERS) { parameter -> code.body(parameter) { visit(this, it, path) } }
        code.body(node) { visit(this, it, path) }
    }

    private fun property(code: NamedCode, node: Int, path: NamePath) {
        val tree = code.tree
        val inner = named(path, code.name(node)).local()
        val flags = PropertyFlags(tree[node, Slot.FLAGS])
        if (flags.isDelegated) {
            number(inner)
            if (code.source === source) delegateReferences += if (flags.isVar) 2 else 1
        }
        val field = tree[node, Slot.BACKING_FIELD]
        if (field != IrTree.NONE && isStatic(tree, field)) visit(code, field, inner)
        for (slot in ACCESSORS) if (tree[node, slot] != IrTree.NONE) body(code, tree[node, slot], inner)
    }

    private fun enumEntry(code: NamedCode, node: Int, path: NamePath) {
        code.body(node) { visit(this, it, path) }
        code.tree.forEachChild(node, Slot.CORRESPONDING_CLASS) { visit(code, it, path) }
    }

    private fun variable(code: NamedCode, node: Int, path: NamePath) {
        val inner = if (code.origin(node) in SKIPPED) path else named(path, code.name(node), isVariable = true)
        code.tree.forEachChild(node, Slot.INITIAL_VALUE) { visit(code, it, inner) }
    }

    private fun localProperty(code: NamedCode, node: Int, path: NamePath) {
        val inner = named(path, code.name(node))
        number(inner)
        for (slot in intArrayOf(Slot.DELEGATE_VARIABLE, *ACCESSORS)) code.tree.forEachChild(node, slot) { visit(code, it, inner) }
    }

    private fun functionReference(code: NamedCode, node: Int, path: NamePath) {
        val tree = code.tree
        val invoke = tree[node, Slot.INVOKE_FUNCTION]
        val target = tree[node, Slot.REFLECTION_TARGET]
        val inner = if (target == IrTree.NONE) number(path) else reference(path, nameOf(code, target))
        val method = tree[node, Slot.SYMBOL]
        closure(code, invoke, if (method == IrTree.NONE) INVOKE else nameOf(code, method), inner)
        tree.forEachChild(node, Slot.ARGUMENTS) { visit(code, it, path) }
    }

    private fun propertyReference(code: NamedCode, node: Int, path: NamePath) {
        val tree = code.tree
        val target = tree[node, Slot.REFLECTION_TARGET]
        if (tree[node, Slot.ARGUMENTS] == IrTree.NONE && code.origin(node) == DELEGATE) return
        if (target != IrTree.NONE && SymbolReference(target).kind != SymbolKind.LOCAL_DELEGATED_PROPERTY) {
            val name = nameOf(code, target)
            closure(code, tree[node, Slot.GETTER_FUNCTION], INVOKE, reference(path, "<get-$name>"))
            tree[node, Slot.SETTER_FUNCTION].takeIf { it != IrTree.NONE }?.let { closure(code, it, INVOKE, reference(path, "<set-$name>")) }
        }
        tree.forEachChild(node, Slot.ARGUMENTS) { visit(code, it, path) }
    }

    private fun closure(code: NamedCode, function: Int, method: String, path: NamePath) {
        code.names.names.putIfAbsent(code.tree[function, Slot.SYMBOL], path.text)
        val inner = path.append(method)
        if (FunctionFlags(code.tree[function, Slot.FLAGS]).isSuspend) number(inner)
        body(code, function, inner)
    }

    private fun inlined(code: NamedCode, node: Int, path: NamePath) {
        val tree = code.tree
        val callee = tree[node, Slot.SYMBOL]
        if (path.isInlined || callee == IrTree.NONE) return children(code, node, path)
        val (arguments, statements) = buildList { tree.forEachChild(node, Slot.STATEMENTS, ::add) }
            .partition { tree.kind(it) == NodeKind.VARIABLE && code.origin(it) in ARGUMENTS }
        for (argument in arguments) visit(code, argument, path)
        val inner = path.inlined(nameOf(code, callee))
        for (statement in statements) visit(code, statement, inner)
    }

    private fun convert(code: NamedCode, node: Int) {
        val type = program.types.erased(code.source.scope, code.tree[node, Slot.OPERAND_TYPE]).declaration ?: return
        converted.putIfAbsent(type, container)
    }

    private fun reference(path: NamePath, target: String): NamePath = path.append("\$FUNCTION_REFERENCE_FOR$$target$${references++}")

    private fun named(path: NamePath, name: String, isVariable: Boolean = false): NamePath =
        if (name.startsWith('<')) number(path, isVariable) else path.append(name, isVariable)

    private fun number(path: NamePath, isVariable: Boolean = false): NamePath =
        path.append(counts.merge(path.text.uppercase(), 1, Int::plus).toString(), isVariable)

    private fun nameOf(code: NamedCode, symbol: Int): String {
        functions[code.source to symbol]?.let { return it }
        val reference = SymbolReference(symbol)
        val declared = program.resolver.declared(code.source.scope, reference)
        return declared?.simpleName ?: code.source.name(reference).substringAfterLast('/').substringAfterLast('.')
    }

    private companion object {
        const val INVOKE = "invoke"
        const val DELEGATE = "PROPERTY_REFERENCE_FOR_DELEGATE"
        const val LAMBDA = "LOCAL_FUNCTION_FOR_LAMBDA"
        val ACCESSORS = intArrayOf(Slot.GETTER_FUNCTION, Slot.SETTER_FUNCTION)
        val SKIPPED = setOf("FOR_LOOP_ITERATOR", "IR_TEMPORARY_VARIABLE", "PROPERTY_DELEGATE")
        val ARGUMENTS = setOf("IR_TEMPORARY_VARIABLE_FOR_INLINED_PARAMETER", "IR_TEMPORARY_VARIABLE_FOR_INLINED_EXTENSION_RECEIVER")
    }
}
