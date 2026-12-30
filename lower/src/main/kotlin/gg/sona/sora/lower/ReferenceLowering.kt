package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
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
    private val reflection = CallableReflection(context)

    fun functionReference(node: Int): Int {
        val isOwning = context.takeOwning()
        val lent = context.takeLent()
        val bound = bound(node) ?: return Flow.NONE
        return functionReference(node, bound, isOwning, lent)
    }

    fun propertyReference(node: Int): Int {
        val bound = bound(node) ?: return Flow.NONE
        return propertyReference(node, bound)
    }

    fun name(node: Int): String = reflection.name(node)

    fun create(node: Int, bound: IntArray, lent: MutableList<Int>? = null): Int =
        if (tree.kind(node) == NodeKind.RICH_FUNCTION_REFERENCE) functionReference(node, bound, lent != null, lent) else propertyReference(node, bound)

    fun bound(node: Int): IntArray? = bound(node, InlineLambda.invoked(tree, node))

    private fun functionReference(node: Int, bound: IntArray, isOwning: Boolean, lent: MutableList<Int>?): Int {
        val type = checkNotNull(program.types.erased(context.scope, tree[node, Slot.TYPE]).declaration)
        val invoke = tree[node, Slot.INVOKE_FUNCTION]
        val closure = program.closures.of(context.scope, tree, invoke, method(node, type), type, bound.size, reflection.ofFunction(node, bound.size))
        return instantiate(closure, bound, isOwning, lent)
    }

    private fun propertyReference(node: Int, bound: IntArray): Int {
        val getter = tree[node, Slot.GETTER_FUNCTION]
        val setter = tree[node, Slot.SETTER_FUNCTION]
        val arity = context.scope.declare(tree, getter).parameters.size - bound.size
        val accessors = arrayListOf(accessor(node, "kotlin.reflect", "KFunction$arity", getter, bound.size))
        if (setter != IrTree.NONE) accessors.add(accessor(node, "kotlin", "Function${arity + 1}", setter, bound.size))
        val prefix = if (setter == IrTree.NONE) "KProperty" else "KMutableProperty"
        val type = program.resolver.classNamed("kotlin.native.internal", "$prefix${arity}Impl")
        val name = program.string(name(node))
        if (accessors.all { checkNotNull(it.closure).isEmpty }) {
            val values = PROPERTY_FIELDS.zip(listOf(name) + accessors.map(program.closures::instance))
            return builder.objectAddress(program.reflection.instance(type, *values.toTypedArray()))
        }
        val constructor = type.members.first { it.kind == NodeKind.CONSTRUCTOR }
        val info = program.classes.of(type)
        val arguments = intArrayOf(builder.objectAddress(name), builder.nullRef(), *accessors.map { instantiate(it, bound) }.toIntArray())
        val instance = heap.allocate(info.typeInfo, info.layout)
        calls.invoke(program.function(constructor), program.signature(constructor), intArrayOf(instance, *arguments))
        return instance
    }

    private fun method(node: Int, type: Declaration): Declaration =
        if (tree[node, Slot.SYMBOL] == IrTree.NONE) program.resolver.abstractFunction(type) else context.resolve(node)

    fun convert(node: Int): Int {
        val value = function.lower(tree[node, Slot.VALUE], Representation.REFERENCE)
        if (!flow.isReachable) return Flow.NONE
        val type = checkNotNull(program.types.erased(context.scope, tree[node, Slot.OPERAND_TYPE]).declaration)
        val info = program.closures.conversion(context.scope, type)
        val result = flow.join(Representation.REFERENCE)
        val isNull = flow.split(builder.compare(IntPredicate.EQ, value, builder.nullRef()))
        flow.jump(result, value)
        flow.enterFalse(isNull)
        val instance = heap.allocate(info.typeInfo, info.layout)
        val slot = checkNotNull(info.closure).shape.own.single()
        heap.initialize(instance, slot, value)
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
        heap.initialize(instance, slot, heap.typeInfo(value))
        return instance
    }

    private fun accessor(node: Int, packageName: String, name: String, accessor: Int, boundCount: Int): ClassInfo {
        val type = program.resolver.classNamed(packageName, name)
        val method = checkNotNull(program.resolver.functionNamed("${type.name}.invoke"))
        return program.closures.of(context.scope, tree, accessor, method, type, boundCount, reflection.ofAccessor(node, accessor, boundCount))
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

    private fun instantiate(type: ClassInfo, bound: IntArray, isOwning: Boolean = false, lent: MutableList<Int>? = null): Int {
        val closure = checkNotNull(type.closure)
        if (closure.isEmpty) return builder.objectAddress(program.closures.instance(type))
        val values = bound + closure.captures.map { function.captured(it, lent) }
        val instance = heap.allocate(type.typeInfo, type.layout, isOwning)
        closure.keys.forEachIndexed { index, key ->
            val slot = closure.shape.slot(key)
            heap.initialize(instance, slot, values[index])
        }
        return instance
    }

    private companion object {
        val PROPERTY_FIELDS = listOf("_name", "getter", "setter")
    }
}
