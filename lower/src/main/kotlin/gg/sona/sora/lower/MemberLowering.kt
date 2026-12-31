package gg.sona.sora.lower

import gg.sona.sora.klib.ClassKind
import gg.sona.sora.klib.ConstKind
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.lower.ownership.ir.Closer
import gg.sona.sora.mir.MirType

internal class MemberLowering(private val context: LoweringContext, private val function: FunctionLowering) {
    private val program = context.program
    private val tree = context.tree
    private val builder = context.builder
    private val heap = context.heap
    private val flow = context.flow

    fun get(node: Int): Int {
        val field = field(node)
        val constant = field.constant
        val isStatic = field.field.isStatic
        if (isStatic && field.field.isFinal && constant?.isImmediate(program.types.ofField(field)) == true) {
            return convert(immediate(field, constant), field, node)
        }
        if (!isStatic && program.types.isUnboxed(checkNotNull(field.owner))) return underlying(field, node)
        program.storages.constantOf(field)?.let { return constant(it, field, node) }
        val holder = holder(field, node)
        if (!flow.isReachable) return Flow.NONE
        return convert(function.lateness.check(field, load(holder, slot(field), isVolatile(field))), field, node)
    }

    fun read(field: Declaration, receiver: Int): Int =
        load(if (field.field.isStatic) holder(program.storages.holding(field)) else receiver, slot(field), isVolatile(field))

    fun set(node: Int): Int {
        val field = field(node)
        function.closings.replaced(node)?.let { return replace(node, field, tree[node, Slot.RECEIVER], tree[node, Slot.VALUE], it) }
        if (!field.field.isStatic && program.types.isUnboxed(checkNotNull(field.owner))) throw UnsupportedFeatureException("Assignment to ${field.name}")
        val slot = slot(field)
        val holder = holder(field, node)
        val value = function.lower(tree[node, Slot.VALUE], slot.representation)
        if (!flow.isReachable) return Flow.NONE
        store(holder, slot, value, isVolatile(field))
        function.closings.store(field)
        function.closings.refill(node)
        return Flow.NONE
    }

    fun setByAccessor(node: Int, accessor: Declaration, closer: Closer): Int {
        val field = checkNotNull(accessor.parent).members.first { it.kind == NodeKind.FIELD }
        val arguments = context.children(node, Slot.ARGUMENTS)
        return replace(node, field, arguments.first(), arguments.last(), closer)
    }

    private fun replace(node: Int, field: Declaration, receiver: Int, content: Int, closer: Closer): Int {
        val slot = slot(field)
        val holder = function.lower(receiver, Representation.REFERENCE)
        val value = function.lower(content, slot.representation)
        if (!flow.isReachable) return Flow.NONE
        val old = load(holder, slot, isVolatile(field))
        val wasFilled = function.closings.isFilled(field)
        store(holder, slot, value, isVolatile(field))
        function.closings.store(field)
        function.closings.refill(node)
        function.closings.closeOld(old, slot.representation, wasFilled, closer)
        return Flow.NONE
    }

    fun instance(node: Int): Int {
        val type = context.resolve(node)
        return if (program.objective.isClassObject(type)) function.objectives.classObject(checkNotNull(type.owner)) else instanceOf(type)
    }

    fun instanceOf(type: Declaration): Int {
        val storage = program.storages.ofObject(type)
        val owner = if (type.classFlags.kind == ClassKind.COMPANION_OBJECT) initializerOf(checkNotNull(type.owner)) else null
        listOfNotNull(owner, storage.initializer).distinct().forEach(::ensure)
        return holder(storage)
    }

    fun holder(storage: StaticStorage): Int {
        if (storage.isDeferred) storage.initializer?.let(::ensure)
        return if (storage.isThreadLocal) flow.call(storage.accessor, MirType.REF) else builder.objectAddress(storage.global)
    }

    private fun initializerOf(owner: Declaration): LazyInitializer? =
        if (owner.classFlags.kind == ClassKind.ENUM_CLASS) program.storages.ofEnum(owner).initializer else program.storages.of(owner).initializer

    fun ensure(initializer: LazyInitializer) {
        val done = flow.join()
        val isPending = flow.split(heap.isInitialized(initializer))
        flow.jump(done)
        flow.enterFalse(isPending)
        flow.call(initializer.function, MirType.VOID)
        flow.jump(done)
        flow.place(done)
    }

    fun load(holder: Int, slot: FieldSlot, isVolatile: Boolean = false): Int =
        heap.load(holder, slot, isVolatile)

    fun store(holder: Int, slot: FieldSlot, value: Int, isVolatile: Boolean = false) =
        heap.store(holder, slot, value, isVolatile)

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
        if (field.constant?.isZero(slot.representation) == true) return
        val value = initialValue(field, slot.representation) ?: return
        if (!flow.isReachable) return
        store(holder, slot, value)
        function.closings.store(field)
    }

    fun initialValue(field: Declaration, representation: Representation): Int? {
        if (field[Slot.INITIALIZER] == IrTree.NONE) return null
        return function.lower(context.initializer(field), representation)
    }

    private fun underlying(field: Declaration, node: Int): Int {
        val owner = program.types.ofValueClass(checkNotNull(field.owner))
        val value = function.lower(tree[node, Slot.RECEIVER], owner)
        if (!flow.isReachable) return Flow.NONE
        val component = program.types.tuples.componentsOf(checkNotNull(field.owner))?.first { it.field == field } ?: return convert(value, field, node)
        return convert(heap.tuples.slice(value, component.first, component.representation), field, node)
    }

    private fun constant(value: StaticValue, field: Declaration, node: Int): Int {
        if (!field.field.isStatic) function.lower(tree[node, Slot.RECEIVER], Representation.REFERENCE)
        if (!flow.isReachable) return Flow.NONE
        val result = when {
            value.isNull -> builder.nullRef()
            value.kind == ValueKind.REFERENCE -> builder.objectAddress(value.bits.toInt())
            else -> builder.const(value.kind.type, value.bits)
        }
        return convert(result, field, node)
    }

    private fun isVolatile(field: Declaration): Boolean = Annotations.has(field, VOLATILE)

    private fun field(node: Int): Declaration = context.resolve(node)

    private fun slot(field: Declaration): FieldSlot =
        if (field.field.isStatic) program.storages.holding(field).shape.slot(field) else program.shapes.of(checkNotNull(field.owner)).slot(field)

    private fun holder(field: Declaration, node: Int): Int =
        if (field.field.isStatic) holder(program.storages.holding(field))
        else function.lower(tree[node, Slot.RECEIVER], Representation.REFERENCE)

    private fun convert(value: Int, field: Declaration, node: Int): Int =
        function.casts.refine(
            value, program.types.ofField(field), { program.bounds.of(field.scope, field[Slot.TYPE], field) }, node, function.representation(node),
        )

    private fun immediate(field: Declaration, constant: ConstantValue): Int {
        val representation = program.types.ofField(field)
        return when {
            representation.isPrimitive -> builder.const(representation.type, constant.bits)
            constant.kind == ConstKind.NULL -> builder.nullRef()
            else -> builder.objectAddress(program.string(field.source.string(constant.bits.toInt())))
        }
    }

    private companion object {
        const val VOLATILE = "kotlin.concurrent/Volatile"
    }
}
