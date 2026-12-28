package gg.sona.sora.lower

import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirType

internal class CoroutineFrame(
    private val info: ClassInfo,
    private val shape: ClassShape,
    private val completion: FieldSlot,
    private val constructor: Int,
    private val analysis: CoroutineAnalysis,
) {
    private val label = shape.find(LABEL)

    val hasLabel: Boolean get() = label != null

    fun allocate(builder: MirBuilder, heap: HeapEmitter, suspension: Suspension, completion: Int, value: (Int) -> Int): Int {
        val frame = heap.allocate(info.typeInfo, shape.layout)
        fill(builder, heap, frame, suspension, value)
        builder.call(constructor, MirType.VOID, frame, completion)
        return frame
    }

    fun save(builder: MirBuilder, heap: HeapEmitter, frame: Int, suspension: Suspension, value: (Int) -> Int) {
        val stale = analysis.staleSlots(suspension).map(shape::slot)
        if (stale.isNotEmpty() || filled(suspension).any { it.second.representation.isReference }) heap.remember(frame)
        fill(builder, heap, frame, suspension, value)
        for (slot in stale) initialize(builder, heap, frame, slot, builder.nullRef())
    }

    fun store(builder: MirBuilder, heap: HeapEmitter, frame: Int, value: Int, stored: Int) {
        val slot = shape.slot(analysis.slot(value))
        heap.store(frame, builder.offset(frame, slot.offset), slot.representation, stored, slot.aliasGroup)
    }

    fun load(builder: MirBuilder, heap: HeapEmitter, frame: Int, value: Int): Int = load(builder, heap, frame, shape.slot(analysis.slot(value)))

    fun loadLabel(builder: MirBuilder, heap: HeapEmitter, frame: Int): Int = load(builder, heap, frame, checkNotNull(label))

    fun loadCompletion(builder: MirBuilder, heap: HeapEmitter, frame: Int): Int = load(builder, heap, frame, completion)

    private fun fill(builder: MirBuilder, heap: HeapEmitter, frame: Int, suspension: Suspension, value: (Int) -> Int) {
        label?.let { initialize(builder, heap, frame, it, builder.const(MirType.I32, suspension.label.toLong())) }
        for ((spilled, slot) in filled(suspension)) initialize(builder, heap, frame, slot, value(spilled))
    }

    private fun filled(suspension: Suspension): List<Pair<Int, FieldSlot>> =
        analysis.spilledAt(suspension).filter { analysis.isDefinedBefore(it, suspension) }.map { it to shape.slot(analysis.slot(it)) }

    private fun initialize(builder: MirBuilder, heap: HeapEmitter, frame: Int, slot: FieldSlot, value: Int) =
        heap.initialize(builder.offset(frame, slot.offset), slot.representation, value, slot.aliasGroup)

    private fun load(builder: MirBuilder, heap: HeapEmitter, frame: Int, slot: FieldSlot): Int =
        heap.load(builder.offset(frame, slot.offset), slot.representation, slot.aliasGroup)

    companion object {
        const val LABEL = "label"
    }
}
