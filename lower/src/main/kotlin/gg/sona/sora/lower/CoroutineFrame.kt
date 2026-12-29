package gg.sona.sora.lower

import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirType

internal class CoroutineFrame(
    private val info: ClassInfo,
    private val shape: ClassShape,
    private val completion: FieldSlot,
    private val context: FieldSlot,
    private val contextReader: Int,
    private val analysis: CoroutineAnalysis,
) {
    private val label = shape.find(LABEL)

    val hasLabel: Boolean get() = label != null

    fun allocate(builder: MirBuilder, heap: HeapEmitter, suspension: Suspension, completion: Int, value: (Int) -> Int): Int {
        val inherited = builder.call(contextReader, MirType.REF, completion)
        val frame = heap.allocate(info.typeInfo, shape.layout)
        fill(builder, heap, frame, suspension, value)
        heap.initialize(frame, this.completion, completion)
        heap.initialize(frame, context, inherited)
        return frame
    }

    fun save(builder: MirBuilder, heap: HeapEmitter, frame: Int, suspension: Suspension, value: (Int) -> Int) {
        val stale = analysis.staleSlots(suspension).map(shape::slot)
        if (stale.isNotEmpty() || filled(suspension).any { it.second.representation.isReference }) heap.remember(frame)
        fill(builder, heap, frame, suspension, value)
        for (slot in stale) heap.initialize(frame, slot, builder.nullRef())
    }

    fun store(heap: HeapEmitter, frame: Int, value: Int, stored: Int) = heap.store(frame, shape.slot(analysis.slot(value)), stored)

    fun load(heap: HeapEmitter, frame: Int, value: Int): Int = heap.load(frame, shape.slot(analysis.slot(value)))

    fun loadLabel(heap: HeapEmitter, frame: Int): Int = heap.load(frame, checkNotNull(label))

    fun loadCompletion(heap: HeapEmitter, frame: Int): Int = heap.load(frame, completion)

    private fun fill(builder: MirBuilder, heap: HeapEmitter, frame: Int, suspension: Suspension, value: (Int) -> Int) {
        label?.let { heap.initialize(frame, it, builder.const(MirType.I32, suspension.label.toLong())) }
        for ((spilled, slot) in filled(suspension)) heap.initialize(frame, slot, value(spilled))
    }

    private fun filled(suspension: Suspension): List<Pair<Int, FieldSlot>> =
        analysis.spilledAt(suspension).filter { analysis.isDefinedBefore(it, suspension) }.map { it to shape.slot(analysis.slot(it)) }

    companion object {
        const val LABEL = "label"
    }
}
