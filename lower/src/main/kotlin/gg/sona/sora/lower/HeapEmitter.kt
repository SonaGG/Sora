package gg.sona.sora.lower

import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MemoryFlag
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

class HeapEmitter(private val builder: MirBuilder, private val runtime: RuntimeSymbols) {
    internal val tuples = Tuples(builder)

    var block = 0
        private set

    private var isCold = false

    fun startBlock(): Int = builder.startBlock().also { block = it }

    internal fun isInitialized(initializer: LazyInitializer): Int {
        val group = if (initializer.isRevocable) 0 else AliasGroup.mask(AliasGroup.INITIALIZATION)
        val state = builder.load(MirType.I32, builder.globalAddress(initializer.flag), 4, MemoryFlag.ACQUIRE.mask or group)
        return builder.compare(IntPredicate.EQ, state, builder.const(MirType.I32, 1))
    }

    internal inline fun <T> outOfLine(action: () -> T): T {
        val outer = isCold
        isCold = true
        return action().also { isCold = outer }
    }

    fun allocate(typeInfo: Int, layout: ObjectLayout, isOwned: Boolean = false): Int {
        if (isCold && !isOwned) return builder.call(runtime.allocate, MirType.REF, builder.globalAddress(typeInfo), builder.const(MirType.I32, 0))
        val size = layout.instanceSize + ObjectLayout.ALIGNMENT - 1 and -ObjectLayout.ALIGNMENT
        return builder.call(runtime.create, MirType.REF, builder.globalAddress(typeInfo), builder.const(MirType.I64, if (isOwned) size.toLong() or OWNED else size.toLong()))
    }

    internal fun reclaim(value: Int, size: Int = 0) {
        builder.call(runtime.reclaim, MirType.VOID, value, builder.const(MirType.I32, size.toLong()))
    }

    internal fun absent(representation: Representation): Int {
        val leaves = representation.leaves.map { if (it.isReference || it.kind == ValueKind.POINTER) builder.nullRef(it.type) else builder.const(it.type, 0) }
        return if (representation.isTuple) tuples.create(leaves.toIntArray()) else leaves.single()
    }

    fun allocateArray(typeInfo: Int, layout: ObjectLayout, count: Int, failure: Int) {
        val type = builder.globalAddress(typeInfo)
        val first = builder.nextBlock
        val isLarge = builder.compare(IntPredicate.UGT, count, builder.const(MirType.I32, MAXIMUM_INLINE_BYTES / layout.elementSize))
        builder.branch(isLarge, first + 2, first)
        startBlock()
        val wide = builder.convert(MirOp.ZEXT, count, MirType.I64)
        val elements = builder.binary(MirOp.MUL, wide, builder.const(MirType.I64, layout.elementSize.toLong()))
        val padding = layout.instanceSize + ObjectLayout.ALIGNMENT - 1L
        val padded = builder.binary(MirOp.ADD, elements, builder.const(MirType.I64, padding))
        val size = builder.binary(MirOp.AND, padded, builder.const(MirType.I64, -ObjectLayout.ALIGNMENT.toLong()))
        val top = reserve(typeInfo, first + 1, first + 2) { builder.binary(MirOp.ADD, it, size) }
        storeType(top, type)
        builder.branch(first + 5)
        startBlock()
        builder.branch(builder.compare(IntPredicate.SLT, count, builder.const(MirType.I32, 0)), first + 3, first + 4)
        startBlock()
        builder.call(failure, MirType.VOID)
        builder.unreachable()
        startBlock()
        val created = builder.call(runtime.allocate, MirType.REF, type, count)
        builder.branch(first + 5)
        startBlock()
        val array = builder.phi(MirType.REF, 2)
        builder.setIncoming(array, 0, first + 1, top)
        builder.setIncoming(array, 1, first + 4, created)
        builder.store(builder.offset(array, ArrayType.LENGTH_OFFSET), count, COMPRESSED_SIZE, AliasGroup.mask(AliasGroup.LENGTH))
        builder.ret(array)
    }

    fun arrayLength(array: Int): Int =
        builder.load(MirType.I32, builder.offset(array, ArrayType.LENGTH_OFFSET), COMPRESSED_SIZE, AliasGroup.mask(AliasGroup.LENGTH))

    fun typeInfo(reference: Int): Int =
        builder.toPointer(builder.load(MirType.I32, reference, COMPRESSED_SIZE, AliasGroup.mask(AliasGroup.TYPE)))

    fun state(reference: Int): Int {
        val flags = AliasGroup.mask(AliasGroup.STATE) or MemoryFlag.RELAXED.mask
        return builder.load(MirType.I32, builder.offset(reference, STATE_OFFSET), COMPRESSED_SIZE, flags)
    }

    fun exception(): Int = builder.load(MirType.REF, builder.offset(builder.thread(), EXCEPTION_OFFSET), POINTER_SIZE)

    fun threadLocals(): Int = builder.load(MirType.REF, builder.offset(builder.thread(), LOCALS_OFFSET), POINTER_SIZE)

    fun loadReference(holder: Int, offset: Int): Int = load(builder.offset(holder, offset), Representation.REFERENCE, 0)

    fun initializeReference(holder: Int, offset: Int, value: Int) =
        initialize(builder.offset(holder, offset), Representation.REFERENCE, value, 0)

    fun storeReference(holder: Int, offset: Int, value: Int) =
        store(holder, builder.offset(holder, offset), Representation.REFERENCE, value, 0)

    internal fun address(holder: Int, slot: FieldSlot): Int = builder.offset(holder, slot.offset, slot.number)

    internal fun load(holder: Int, slot: FieldSlot, isVolatile: Boolean = false): Int =
        if (slot.representation.isTuple) tuples.create(IntArray(slot.parts.size) { load(holder, slot.parts[it]) })
        else load(address(holder, slot), slot.representation, slot.aliasGroup, isVolatile)

    internal fun initialize(holder: Int, slot: FieldSlot, value: Int, isVolatile: Boolean = false) {
        val values = tuples.parts(value)
        slot.parts.forEachIndexed { index, part -> initialize(address(holder, part), part.representation, values[index], part.aliasGroup, isVolatile) }
    }

    internal fun store(holder: Int, slot: FieldSlot, value: Int, isVolatile: Boolean = false) {
        if (slot.parts.any { it.representation.isReference }) remember(holder)
        initialize(holder, slot, value, isVolatile)
    }

    fun load(address: Int, representation: Representation, aliasGroup: Int, isVolatile: Boolean = false): Int {
        val flags = AliasGroup.mask(aliasGroup) or volatility(isVolatile)
        if (representation.isReference) return builder.decode(builder.load(MirType.NARROW, address, COMPRESSED_SIZE, flags))
        val type = if (isVolatile && representation.type == MirType.I1) MirType.I8 else representation.type
        val value = builder.load(type, address, representation.alignment, flags)
        return if (type == representation.type) value else builder.convert(MirOp.TRUNC, value, MirType.I1)
    }

    fun initialize(address: Int, representation: Representation, value: Int, aliasGroup: Int, isVolatile: Boolean = false) {
        val stored = when {
            representation.isReference -> builder.encode(value)
            isVolatile && representation.type == MirType.I1 -> builder.convert(MirOp.ZEXT, value, MirType.I8)
            else -> value
        }
        builder.store(address, stored, representation.alignment, AliasGroup.mask(aliasGroup) or volatility(isVolatile))
    }

    fun store(holder: Int, address: Int, representation: Representation, value: Int, aliasGroup: Int, isVolatile: Boolean = false) {
        if (representation.isReference) remember(holder)
        initialize(address, representation, value, aliasGroup, isVolatile)
    }

    internal fun storeElement(array: Int, address: Int, type: ArrayType, value: Int) {
        if (type.element.isReference) remember(array) { builder.call(runtime.rememberElement, MirType.VOID, array, address) }
        initialize(address, type.element, value, AliasGroup.elements(type.element.kind))
    }

    fun rememberElements(array: Int, addresses: List<Int>) = remember(array) {
        for (address in addresses) builder.call(runtime.rememberElement, MirType.VOID, array, address)
    }

    fun remember(holder: Int) = remember(holder) { builder.call(runtime.remember, MirType.VOID, holder) }

    private inline fun remember(holder: Int, log: () -> Unit) {
        if (!runtime.collects) return
        val unlogged = builder.binary(MirOp.AND, state(holder), builder.const(MirType.I32, UNLOGGED))
        val logging = builder.nextBlock
        builder.branch(builder.compare(IntPredicate.EQ, unlogged, builder.const(MirType.I32, 0)), logging + 1, logging)
        startBlock()
        log()
        builder.branch(logging + 1)
        startBlock()
    }

    private inline fun reserve(typeInfo: Int, fast: Int, slow: Int, end: (Int) -> Int): Int {
        val flags = AliasGroup.mask(AliasGroup.THREAD)
        val thread = builder.thread()
        val changing = flags or MemoryFlag.RELAXED.mask
        val top = builder.load(MirType.I64, thread, POINTER_SIZE, changing)
        val limit = builder.load(MirType.I64, builder.offset(thread, LIMIT_OFFSET), POINTER_SIZE, changing)
        val next = end(top)
        builder.branch(builder.compare(IntPredicate.ULE, next, limit), fast, slow)
        startBlock()
        builder.store(thread, next, POINTER_SIZE, flags)
        return builder.toReference(top, typeInfo)
    }

    private fun volatility(isVolatile: Boolean): Int = if (isVolatile) MemoryFlag.VOLATILE.mask else 0

    private fun storeType(address: Int, type: Int) {
        builder.store(address, builder.typeWord(type), ObjectLayout.ALIGNMENT, AliasGroup.mask(AliasGroup.TYPE))
    }

    private companion object {
        const val POINTER_SIZE = 8
        const val COMPRESSED_SIZE = 4
        const val LIMIT_OFFSET = 8
        const val EXCEPTION_OFFSET = 24
        const val LOCALS_OFFSET = 56
        const val STATE_OFFSET = 4
        const val UNLOGGED = 2L
        const val OWNED = Long.MIN_VALUE
        const val MAXIMUM_INLINE_BYTES = 65536L
    }
}
