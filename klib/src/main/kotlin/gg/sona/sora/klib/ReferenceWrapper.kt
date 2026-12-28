package gg.sona.sora.klib

internal class ReferenceWrapper(
    private val name: String,
    private val function: Int,
    private val target: SymbolReference,
    private val operation: Message,
    private val typeArguments: IntArray,
    private val parameterTypes: List<Int>,
    private val argumentOrder: List<Int>,
    private val resultType: Int,
) {
    fun name(symbol: Int): String = if (symbol == function) name else "$name#${symbol - function}"

    fun declare(tree: IrTree, source: Int, body: Int, flags: Int): Int {
        val node = node(tree, Message.FUNCTION, tree[source, Slot.START_OFFSET], tree[source, Slot.END_OFFSET], resultType)
        tree.set(node, Slot.SYMBOL, SymbolReference.of(SymbolKind.FUNCTION, function).code)
        tree.set(node, Slot.FLAGS, flags)
        tree.set(node, Slot.BODY, body)
        parameterTypes.forEachIndexed { index, type ->
            val parameter = node(tree, Message.VALUE_PARAMETER, tree[source, Slot.START_OFFSET], tree[source, Slot.END_OFFSET], type)
            tree.set(parameter, Slot.SYMBOL, parameter(index))
            tree.append(node, Slot.PARAMETERS, parameter)
        }
        return node
    }

    fun body(tree: IrTree, position: Int): Int {
        val block = node(tree, Message.BLOCK_BODY, position, position, IrTree.NONE)
        val access = access(tree, position)
        if (resultType == FunctionInterfaceBuilder.UNIT_TYPE) {
            tree.append(block, Slot.STATEMENTS, access)
            return block
        }
        val result = node(tree, Message.RETURN, position, position, resultType)
        tree.set(result, Slot.SYMBOL, SymbolReference.of(SymbolKind.FUNCTION, function).code)
        tree.set(result, Slot.VALUE, access)
        tree.append(block, Slot.STATEMENTS, result)
        return block
    }

    private fun access(tree: IrTree, position: Int): Int {
        val node = node(tree, operation, position, position, resultType)
        tree.set(node, Slot.SYMBOL, target.code)
        val arguments = argumentOrder.map { index ->
            node(tree, Message.GET_VALUE, position, position, parameterTypes[index]).also { tree.set(it, Slot.SYMBOL, parameter(index)) }
        }
        when (operation) {
            Message.GET_FIELD -> arguments.firstOrNull()?.let { tree.set(node, Slot.RECEIVER, it) }
            Message.SET_FIELD -> {
                if (arguments.size > 1) tree.set(node, Slot.RECEIVER, arguments.first())
                tree.set(node, Slot.VALUE, arguments.last())
            }
            else -> {
                arguments.forEach { tree.append(node, Slot.ARGUMENTS, it) }
                val block = tree.openBlock(node, Slot.TYPE_ARGUMENTS)
                typeArguments.forEach { tree.push(block, it) }
                if (operation == Message.CONSTRUCTOR_CALL) tree.set(node, Slot.CONSTRUCTOR_TYPE_ARGUMENT_COUNT, typeArguments.size)
            }
        }
        return node
    }

    private fun parameter(index: Int): Int = SymbolReference.of(SymbolKind.VALUE_PARAMETER, function + 1 + index).code

    private fun node(tree: IrTree, message: Message, start: Int, end: Int, type: Int): Int {
        val node = tree.allocate(Schemas[message].template)
        tree.set(node, Slot.START_OFFSET, start)
        tree.set(node, Slot.END_OFFSET, end)
        tree.set(node, Slot.TYPE, type)
        return node
    }
}
