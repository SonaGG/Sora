package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.mir.IntPredicate

internal class ReferenceLowering(
    private val context: LoweringContext,
    private val function: FunctionLowering,
    private val calls: CallLowering,
) {
    private val program = context.program
    private val tree = context.tree
    private val builder = context.builder
    private val heap = context.heap
    private val flow = context.flow

    fun functionReference(node: Int): Int {
        val bound = bound(node) ?: return Flow.NONE
        return functionReference(node, bound)
    }

    fun propertyReference(node: Int): Int {
        val bound = bound(node) ?: return Flow.NONE
        return propertyReference(node, bound)
    }

    fun create(node: Int, bound: IntArray): Int =
        if (tree.kind(node) == NodeKind.RICH_FUNCTION_REFERENCE) functionReference(node, bound) else propertyReference(node, bound)

    fun bound(node: Int): IntArray? = bound(node, InlineLambda.invoked(tree, node))

    private fun functionReference(node: Int, bound: IntArray): Int {
        val type = checkNotNull(program.types.erased(context.scope, tree[node, Slot.TYPE]).declaration)
        val invoke = tree[node, Slot.INVOKE_FUNCTION]
        return instantiate(program.closures.of(context.scope, tree, invoke, context.resolve(node), type, bound.size), bound)
    }

    private fun propertyReference(node: Int, bound: IntArray): Int {
        val getter = tree[node, Slot.GETTER_FUNCTION]
        val setter = tree[node, Slot.SETTER_FUNCTION]
        val arity = context.scope.declare(tree, getter).parameters.size - bound.size
        val name = builder.objectAddress(program.string(propertyName(node)))
        val arguments = arrayListOf(name, builder.nullRef(), accessor("kotlin.reflect", "KFunction$arity", getter, bound))
        if (setter != IrTree.NONE) arguments.add(accessor("kotlin", "Function${arity + 1}", setter, bound))
        val prefix = if (setter == IrTree.NONE) "KProperty" else "KMutableProperty"
        val type = program.resolver.classNamed("kotlin.native.internal", "$prefix${arity}Impl")
        val constructor = type.members.first { it.kind == NodeKind.CONSTRUCTOR }
        val info = program.classes.of(type)
        val instance = heap.allocate(info.typeInfo, info.layout)
        calls.invoke(program.function(constructor), program.signature(constructor), intArrayOf(instance, *arguments.toIntArray()))
        return instance
    }

    fun convert(node: Int): Int {
        val value = function.lower(tree[node, Slot.VALUE], Representation.REFERENCE)
        if (!flow.isReachable) return Flow.NONE
        val type = checkNotNull(program.types.erased(context.scope, tree[node, Slot.OPERAND_TYPE]).declaration)
        val info = program.closures.conversion(type)
        val result = flow.join(Representation.REFERENCE)
        val isNull = flow.split(builder.compare(IntPredicate.EQ, value, builder.nullRef()))
        flow.jump(result, value)
        flow.enterFalse(isNull)
        val instance = heap.allocate(info.typeInfo, info.layout)
        val slot = checkNotNull(info.closure).shape.own.single()
        heap.initialize(builder.offset(instance, slot.offset), slot.representation, value, slot.aliasGroup)
        flow.jump(result, instance)
        return flow.place(result)
    }

    fun classReference(node: Int): Int {
        val type = program.types.erased(context.scope, tree[node, Slot.OPERAND_TYPE]).declaration
            ?: throw UnsupportedFeatureException("Class of a type parameter")
        return builder.objectAddress(program.classes.reference(type))
    }

    fun classOf(node: Int): Int {
        val argument = tree[node, Slot.VALUE]
        val value = function.lower(argument, Representation.REFERENCE)
        if (!flow.isReachable) return Flow.NONE
        program.classes.needsNames = true
        val type = program.classes.classReference
        val info = program.classes.of(type)
        val instance = heap.allocate(info.typeInfo, info.layout)
        val slot = program.shapes.of(type).own.single()
        heap.initialize(builder.offset(instance, slot.offset), slot.representation, heap.typeInfo(value), slot.aliasGroup)
        return instance
    }

    private fun accessor(packageName: String, name: String, node: Int, bound: IntArray): Int {
        val type = program.resolver.classNamed(packageName, name)
        val method = checkNotNull(program.resolver.functionNamed("${type.name}.invoke"))
        return instantiate(program.closures.of(context.scope, tree, node, method, type, bound.size), bound)
    }

    private fun bound(node: Int, invoke: Int): IntArray? {
        val target = context.scope.declare(tree, invoke)
        val nodes = context.children(node, Slot.ARGUMENTS)
        return IntArray(nodes.size) { index ->
            val value = function.lower(nodes[index], program.types.ofParameter(target, target.parameters[index]))
            if (!flow.isReachable) return null
            value
        }
    }

    private fun instantiate(type: ClassInfo, bound: IntArray): Int {
        val closure = checkNotNull(type.closure)
        if (closure.isEmpty) return builder.objectAddress(program.closures.instance(type))
        val values = bound + closure.captures.map(function::captured)
        val instance = heap.allocate(type.typeInfo, type.layout)
        closure.keys.forEachIndexed { index, key ->
            val slot = closure.shape.slot(key)
            heap.initialize(builder.offset(instance, slot.offset), slot.representation, values[index], slot.aliasGroup)
        }
        return instance
    }

    private fun propertyName(node: Int): String {
        val target = tree[node, Slot.REFLECTION_TARGET]
        if (target == IrTree.NONE) return ""
        val symbol = SymbolReference(target)
        val declared = context.scope[symbol]
        return declared?.simpleName ?: context.source.name(symbol).substringAfterLast('/').substringAfterLast('.')
    }
}
