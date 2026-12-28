package gg.sona.sora.klib

class FunctionInterfaceBuilder {
    val tree = IrTree(64)
    val type: Int = node(Message.CLASS, ABSTRACT or (ClassKind.INTERFACE.ordinal shl 6))
    val invoke: Int = node(Message.FUNCTION, ABSTRACT)

    fun build(arity: Int, isSuspend: Boolean): FunctionInterfaceBuilder {
        if (isSuspend) tree.set(invoke, Slot.FLAGS, ABSTRACT or (1 shl 13))
        tree.set(type, Slot.DECLARATIONS, invoke)
        tree.set(invoke, Slot.DISPATCH_RECEIVER, node(Message.VALUE_PARAMETER, 0))
        repeat(arity) { tree.append(invoke, Slot.PARAMETERS, node(Message.VALUE_PARAMETER, 0)) }
        return this
    }

    private fun node(message: Message, flags: Int): Int {
        val node = tree.allocate(Schemas[message].template)
        tree.set(node, Slot.FLAGS, flags)
        tree.set(node, Slot.TYPE, ANY_TYPE)
        tree.set(node, Slot.SYMBOL, node)
        return node
    }

    companion object {
        const val ANY_TYPE = -2
        const val UNIT_TYPE = -3
        private val ABSTRACT = Modality.ABSTRACT.ordinal shl 4
    }
}
