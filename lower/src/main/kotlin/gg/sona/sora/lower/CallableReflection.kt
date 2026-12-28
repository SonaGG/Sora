package gg.sona.sora.lower

import gg.sona.sora.klib.FunctionInterfaceBuilder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference

internal class CallableReflection(private val context: LoweringContext) {
    private val program = context.program
    private val tree = context.tree
    private val unitType by lazy {
        val constructor = program.resolver.classNamed("kotlin", "Unit").members.first { it.kind == NodeKind.CONSTRUCTOR }
        ReflectedType(constructor.scope, constructor[Slot.TYPE], constructor)
    }

    fun ofFunction(node: Int, boundCount: Int): Reflection? {
        val target = tree[node, Slot.REFLECTION_TARGET]
        if (target == IrTree.NONE) return null
        val origin = tree[node, Slot.ORIGIN]
        val invoke = tree[node, Slot.INVOKE_FUNCTION]
        val isAdapter = origin != IrTree.NONE && context.source.string(origin) == INTERFACE_CONSTRUCTOR
        val constructed = if (isAdapter) program.types.erased(context.scope, tree[invoke, Slot.TYPE]).declaration else null
        val identity = constructed ?: program.resolver.identity(context.scope, SymbolReference(target))
        return create(boundCount, invoke, name(node), listOf(identity, isAdapter, tree[node, Slot.REFERENCE_FLAGS] and CONVERSIONS))
    }

    fun ofAccessor(node: Int, accessor: Int, boundCount: Int): Reflection? {
        val target = tree[node, Slot.REFLECTION_TARGET]
        if (target == IrTree.NONE) return null
        val isGetter = accessor == tree[node, Slot.GETTER_FUNCTION]
        val name = if (isGetter) "<get-${name(node)}>" else "<set-${name(node)}>"
        return create(boundCount, accessor, name, listOf(program.resolver.identity(context.scope, SymbolReference(target)), isGetter))
    }

    fun name(node: Int): String {
        val target = tree[node, Slot.REFLECTION_TARGET]
        if (target == IrTree.NONE) return ""
        val symbol = SymbolReference(target)
        val declared = context.scope[symbol]
        return declared?.simpleName ?: context.source.name(symbol).substringAfterLast('/').substringAfterLast('.')
    }

    private fun create(boundCount: Int, invoke: Int, name: String, identity: List<Any>): Reflection {
        val function = context.scope.declare(tree, invoke)
        val shape = listOf(function.isSuspend, function.parameters.size, boundCount)
        val type = tree[invoke, Slot.TYPE]
        val returned = if (type == FunctionInterfaceBuilder.UNIT_TYPE) unitType else ReflectedType(context.scope, type, context.container)
        return Reflection(identity + shape, boundCount, name, returned)
    }

    private companion object {
        const val INTERFACE_CONSTRUCTOR = "FUN_INTERFACE_CONSTRUCTOR_REFERENCE"
        const val CONVERSIONS = 0b111
    }
}
