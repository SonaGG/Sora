package gg.sona.sora.klib

internal class ReferenceUpgrade(private val file: IrFile, private val wrappers: ReferenceWrappers, private val tree: IrTree, private val body: Int) {
    private var wrapped = 0

    fun upgrade(node: Int): Int {
        if (tree.kind(node) == NodeKind.BLOCK) adapted(node)?.let { return it }
        for (slot in ChildSlots.of(tree.kind(node))) upgradeChildren(node, slot)
        return when (tree.kind(node)) {
            NodeKind.FUNCTION_REFERENCE -> functionReference(node)
            NodeKind.PROPERTY_REFERENCE, NodeKind.LOCAL_DELEGATED_PROPERTY_REFERENCE -> propertyReference(node)
            else -> node
        }
    }

    private fun upgradeChildren(node: Int, slot: Int) {
        var previous = IrTree.NONE
        var child = tree[node, slot]
        while (child != IrTree.NONE) {
            val next = tree.next(child)
            val upgraded = upgrade(child)
            if (upgraded != child) {
                tree.set(upgraded, Slot.NEXT, next)
                if (previous == IrTree.NONE) tree.set(node, slot, upgraded) else tree.set(previous, Slot.NEXT, upgraded)
            }
            previous = upgraded
            child = next
        }
    }

    private fun adapted(block: Int): Int? {
        val function = tree[block, Slot.STATEMENTS]
        if (function == IrTree.NONE || tree.kind(function) != NodeKind.FUNCTION) return null
        val last = tree.next(function)
        if (last == IrTree.NONE || tree.next(last) != IrTree.NONE || origin(block) !in ADAPTED) return null
        val isConverted = tree.kind(last) == NodeKind.TYPE_OPERATOR && tree[last, Slot.OPERATOR] == TypeOperator.SAM_CONVERSION.ordinal
        val reference = if (isConverted) tree[last, Slot.VALUE] else last
        if (tree.kind(reference) != NodeKind.FUNCTION_REFERENCE) return null
        upgradeChildren(reference, Slot.ARGUMENTS)
        tree.set(function, Slot.FLAGS, tree[function, Slot.FLAGS] and INLINE.inv())
        tree.set(function, Slot.NEXT, IrTree.NONE)
        val rich = rich(Message.RICH_FUNCTION_REFERENCE, reference, arguments(reference).filter(::isBound))
        tree.set(rich, Slot.INVOKE_FUNCTION, function)
        if (origin(block) !in LAMBDAS) tree.set(rich, Slot.REFLECTION_TARGET, target(reference))
        if (!isConverted) return rich
        tree.set(last, Slot.VALUE, rich)
        return last
    }

    private fun functionReference(node: Int): Int {
        val (name, types) = classifier(tree[node, Slot.TYPE])
        val target = SymbolReference(tree[node, Slot.SYMBOL])
        val operation = if (target.kind == SymbolKind.CONSTRUCTOR) Message.CONSTRUCTOR_CALL else Message.CALL
        val flags = if (SUSPENDING in name) SUSPEND else 0
        val arguments = arguments(node)
        val invoke = wrap(node, arguments, operation, target, types.dropLast(1), types.last(), flags)
        val rich = rich(Message.RICH_FUNCTION_REFERENCE, node, arguments.filter(::isBound))
        tree.set(rich, Slot.INVOKE_FUNCTION, invoke)
        if (origin(node) !in LAMBDAS) tree.set(rich, Slot.REFLECTION_TARGET, target(node))
        return rich
    }

    private fun propertyReference(node: Int): Int {
        val (name, types) = classifier(tree[node, Slot.TYPE])
        val isLocal = tree.kind(node) == NodeKind.LOCAL_DELEGATED_PROPERTY_REFERENCE
        val isDelegate = isLocal || origin(node) == DELEGATED
        val arguments = if (isDelegate) emptyList() else arguments(node)
        val rich = rich(Message.RICH_PROPERTY_REFERENCE, node, arguments.filter(::isBound))
        tree.set(rich, Slot.REFLECTION_TARGET, tree[node, Slot.SYMBOL])
        val getter = accessor(node, arguments, Slot.GETTER, Message.GET_FIELD, types.dropLast(1), types.last(), isDelegate)
        tree.set(rich, Slot.GETTER_FUNCTION, getter)
        if (name.startsWith(MUTABLE)) {
            val setter = accessor(node, arguments, Slot.SETTER, Message.SET_FIELD, types, FunctionInterfaceBuilder.UNIT_TYPE, isDelegate)
            tree.set(rich, Slot.SETTER_FUNCTION, setter)
        }
        return rich
    }

    private fun accessor(
        node: Int,
        arguments: List<Int>,
        slot: Int,
        fieldAccess: Message,
        types: List<Int>,
        result: Int,
        isDelegate: Boolean,
    ): Int {
        val accessor = tree[node, slot]
        val isField = accessor == IrTree.NONE
        val target = SymbolReference(if (isField) tree[node, Slot.FIELD] else accessor)
        val function = wrap(node, arguments, if (isField) fieldAccess else Message.CALL, target, types, result, flags = 0)
        if (isDelegate) tree.set(function, Slot.BODY, IrTree.NONE)
        return function
    }

    private fun wrap(
        node: Int,
        arguments: List<Int>,
        operation: Message,
        target: SymbolReference,
        unbound: List<Int>,
        result: Int,
        flags: Int,
    ): Int {
        val bound = arguments.filter(::isBound).map { tree[it, Slot.TYPE] }
        var nextBound = 0
        var nextUnbound = bound.size
        val order = arguments.map { if (isBound(it)) nextBound++ else nextUnbound++ }
        val remaining = nextUnbound..<bound.size + unbound.size
        val typeArguments = tree[node, Slot.TYPE_ARGUMENTS].takeIf { tree.kind(node) != NodeKind.LOCAL_DELEGATED_PROPERTY_REFERENCE } ?: IrTree.NONE
        val copied = IntArray(tree.count(typeArguments)) { tree.element(typeArguments, it) }
        val index = wrappers.add(body, wrapped++) { name, symbol ->
            ReferenceWrapper(name, symbol, target, operation, copied, bound + unbound, order + remaining, result)
        }
        return wrappers.ofBody(index).declare(tree, node, index, flags)
    }

    private fun rich(message: Message, source: Int, bound: List<Int>): Int {
        val node = tree.allocate(Schemas[message].template)
        for (slot in Slot.START_OFFSET..Slot.TYPE) tree.set(node, slot, tree[source, slot])
        tree.set(node, Slot.ORIGIN, tree[source, Slot.ORIGIN])
        for (argument in bound) {
            tree.set(argument, Slot.NEXT, IrTree.NONE)
            tree.append(node, Slot.ARGUMENTS, argument)
        }
        return node
    }

    private fun arguments(node: Int): List<Int> = buildList { tree.forEachChild(node, Slot.ARGUMENTS, ::add) }

    private fun isBound(argument: Int): Boolean = tree.kind(argument) != NodeKind.MISSING

    private fun target(node: Int): Int = tree[node, Slot.REFLECTION_TARGET].takeIf { it != IrTree.NONE } ?: tree[node, Slot.SYMBOL]

    private fun origin(node: Int): String? = tree[node, Slot.ORIGIN].takeIf { it != IrTree.NONE }?.let(file::string)

    private fun classifier(type: Int): Pair<String, List<Int>> {
        val types = IrTree(64)
        val decoder = IrDecoder(types)
        val node = file.type(type, decoder)
        if (types.kind(node) != NodeKind.SIMPLE_TYPE) throw MalformedKlibException("Callable reference has no class type")
        val projections = types[node, Slot.TYPE_PROJECTIONS]
        val arguments = List(types.count(projections)) { index ->
            val projection = TypeProjection(types.element(projections, index))
            if (projection.isStar) FunctionInterfaceBuilder.ANY_TYPE else projection.type
        }
        val signature = file.signature(SymbolReference(types[node, Slot.SYMBOL]).signature, decoder)
        if (types.kind(signature) != NodeKind.COMMON_SIGNATURE) throw MalformedKlibException("Callable reference has a local type")
        return file.qualifiedName(types, types[signature, Slot.DECLARATION_NAME]) to arguments.ifEmpty { listOf(FunctionInterfaceBuilder.ANY_TYPE) }
    }

    private companion object {
        const val INLINE = 1 shl 10
        const val SUSPEND = 1 shl 13
        const val SUSPENDING = "Suspend"
        const val MUTABLE = "KMutable"
        const val DELEGATED = "PROPERTY_REFERENCE_FOR_DELEGATE"
        val LAMBDAS = setOf("LAMBDA", "INLINE_LAMBDA", "ANONYMOUS_FUNCTION")
        val ADAPTED = LAMBDAS + setOf("ADAPTED_FUNCTION_REFERENCE", "FUNCTION_TYPE_EXPRESSION_CONVERSION", "FUN_INTERFACE_CONSTRUCTOR_REFERENCE")
    }
}
