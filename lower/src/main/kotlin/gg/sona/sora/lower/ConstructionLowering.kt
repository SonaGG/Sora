package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirType

internal class ConstructionLowering(
    private val program: ProgramLowering,
    private val function: FunctionLowering,
    private val source: SourceFile,
    private val tree: IrTree,
    private val builder: MirBuilder,
    private val heap: HeapEmitter,
    private val flow: Flow,
    private val calls: CallLowering,
) {
    fun create(node: Int): Int {
        val constructor = constructor(node)
        val type = checkNotNull(constructor.owner)
        val arguments = calls.arguments(tree, node, constructor) ?: return Flow.NONE
        val info = program.classes.of(type)
        val instance = heap.allocate(info.typeInfo, info.layout)
        calls.construct(arguments, instance)
        return instance
    }

    fun delegate(node: Int, self: Int): Int {
        val constructor = constructor(node)
        if (constructor.name == ANY_CONSTRUCTOR) return Flow.NONE
        val arguments = calls.arguments(tree, node, constructor) ?: return Flow.NONE
        calls.construct(arguments, self)
        return Flow.NONE
    }

    fun fail(node: Int): Int {
        val exception = tree[node, Slot.VALUE]
        if (tree.kind(exception) != NodeKind.CONSTRUCTOR_CALL) throw UnsupportedFeatureException("Throwing a stored exception")
        val constructor = constructor(exception)
        val type = checkNotNull(constructor.owner)
        val arguments = buildList { tree.forEachChild(exception, Slot.ARGUMENTS, ::add) }
        val takesMessage = constructor.parameters.all { program.types.className(constructor.source, constructor.tree[it, Slot.TYPE]) == "kotlin/String" }
        if (!type.name.startsWith("kotlin") || arguments.size > 1 || !takesMessage) {
            throw UnsupportedFeatureException("Throwing ${type.name}")
        }
        val message = arguments.firstOrNull()?.let { function.lower(it, Representation.REFERENCE) } ?: builder.nullRef()
        if (!flow.isReachable) return Flow.NONE
        builder.call(program.runtime.fail, MirType.VOID, builder.objectAddress(program.string(type.dottedName)), message)
        builder.unreachable()
        flow.stop()
        return Flow.NONE
    }

    private fun constructor(node: Int): Declaration = program.resolver.resolve(source, SymbolReference(tree[node, Slot.SYMBOL]))

    private companion object {
        const val ANY_CONSTRUCTOR = "kotlin/Any.<init>"
    }
}
