package gg.sona.sora.lower

import gg.sona.sora.klib.ConstKind
import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirType

internal class MemberLowering(
    private val program: ProgramLowering,
    private val function: FunctionLowering,
    private val source: SourceFile,
    private val tree: IrTree,
    private val builder: MirBuilder,
    private val heap: HeapEmitter,
    private val flow: Flow,
) {
    fun get(node: Int): Int {
        val field = field(node)
        val constant = field.constant
        val isStatic = field.field.isStatic
        if (isStatic && field.field.isFinal && constant?.isImmediate(program.types.ofField(field)) == true) {
            return convert(immediate(field, constant), field, node)
        }
        val holder = holder(field, node)
        if (!flow.isReachable) return Flow.NONE
        return convert(load(holder, slot(field)), field, node)
    }

    fun set(node: Int): Int {
        val field = field(node)
        val slot = slot(field)
        val holder = holder(field, node)
        val value = function.lower(tree[node, Slot.VALUE], slot.representation)
        if (flow.isReachable) store(holder, slot, value)
        return Flow.NONE
    }

    fun instance(node: Int): Int {
        val type = program.resolver.resolve(source, symbol(node))
        val storage = program.storages.ofObject(type)
        storage.initializer?.let(::ensure)
        return builder.objectAddress(storage.global)
    }

    fun ensure(initializer: LazyInitializer) {
        val done = flow.join()
        val isPending = flow.split(heap.isInitialized(initializer.flag))
        flow.jump(done)
        flow.enterFalse(isPending)
        builder.call(initializer.function, MirType.VOID)
        flow.jump(done)
        flow.place(done)
    }

    fun load(holder: Int, slot: FieldSlot): Int = when (slot.representation) {
        Representation.REFERENCE -> heap.loadReference(holder, slot.offset)
        else -> builder.load(slot.representation.type, builder.offset(holder, slot.offset), slot.representation.size)
    }

    fun store(holder: Int, slot: FieldSlot, value: Int) {
        when (slot.representation) {
            Representation.REFERENCE -> heap.storeReference(holder, slot.offset, value)
            else -> builder.store(builder.offset(holder, slot.offset), value, slot.representation.size)
        }
    }

    fun initialize(type: Declaration, self: Int) {
        val shape = program.shapes.of(type)
        for (member in type.members) {
            if (!flow.isReachable) return
            when (member.kind) {
                NodeKind.PROPERTY, NodeKind.FIELD -> {
                    val field = if (member.kind == NodeKind.FIELD) member else member.members.firstOrNull { it.kind == NodeKind.FIELD } ?: continue
                    if (!field.field.isStatic) initialize(self, shape.slot(field))
                }
                NodeKind.ANONYMOUS_INITIALIZER -> function.lowerStatements(member)
                else -> continue
            }
        }
    }

    fun initialize(holder: Int, slot: FieldSlot) {
        val field = checkNotNull(slot.declaration)
        val body = field[Slot.INITIALIZER]
        if (body == IrTree.NONE) return
        val expression = source.file.expressionBody(body, field[Slot.START_OFFSET], IrDecoder(tree))
        val value = function.lower(expression, slot.representation)
        if (flow.isReachable) store(holder, slot, value)
    }

    private fun symbol(node: Int) = SymbolReference(tree[node, Slot.SYMBOL])

    private fun field(node: Int): Declaration = program.resolver.resolve(source, symbol(node))

    private fun slot(field: Declaration): FieldSlot =
        if (field.field.isStatic) program.storages.of(field.source).shape.slot(field) else program.shapes.of(checkNotNull(field.owner)).slot(field)

    private fun holder(field: Declaration, node: Int): Int =
        if (field.field.isStatic) builder.objectAddress(program.storages.of(field.source).global)
        else function.lower(tree[node, Slot.RECEIVER], Representation.REFERENCE)

    private fun convert(value: Int, field: Declaration, node: Int): Int =
        function.coerce(value, program.types.ofField(field), function.representation(node))

    private fun immediate(field: Declaration, constant: ConstantValue): Int {
        val representation = program.types.ofField(field)
        return when {
            representation.isPrimitive -> builder.const(representation.type, constant.bits)
            constant.kind == ConstKind.NULL -> builder.nullRef()
            else -> builder.objectAddress(program.string(field.source.string(constant.bits.toInt())))
        }
    }
}
