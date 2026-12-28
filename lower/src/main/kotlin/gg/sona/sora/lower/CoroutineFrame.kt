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
        val storesReferences = fill(builder, heap, frame, suspension, value)
        for (stale in analysis.staleSlots(suspension)) initialize(builder, heap, frame, shape.slot(stale), builder.nullRef())
        if (storesReferences) heap.remember(frame)
    }

    fun store(builder: MirBuilder, heap: HeapEmitter, frame: Int, value: Int, stored: Int) {
        val slot = shape.slot(analysis.slot(value))
        heap.store(frame, builder.offset(frame, slot.offset), slot.representation, stored, slot.aliasGroup)
    }

    fun load(builder: MirBuilder, heap: HeapEmitter, frame: Int, value: Int): Int = load(builder, heap, frame, shape.slot(analysis.slot(value)))

    fun loadLabel(builder: MirBuilder, heap: HeapEmitter, frame: Int): Int = load(builder, heap, frame, checkNotNull(label))

    fun loadCompletion(builder: MirBuilder, heap: HeapEmitter, frame: Int): Int = load(builder, heap, frame, completion)

    private fun fill(builder: MirBuilder, heap: HeapEmitter, frame: Int, suspension: Suspension, value: (Int) -> Int): Boolean {
        var storesReferences = false
        label?.let { initialize(builder, heap, frame, it, builder.const(MirType.I32, suspension.label.toLong())) }
        for (spilled in analysis.spilledAt(suspension)) {
            if (!analysis.isDefinedBefore(spilled, suspension)) continue
            val slot = shape.slot(analysis.slot(spilled))
            initialize(builder, heap, frame, slot, value(spilled))
            storesReferences = storesReferences || slot.representation.isReference
        }
        return storesReferences
    }

    private fun initialize(builder: MirBuilder, heap: HeapEmitter, frame: Int, slot: FieldSlot, value: Int) =
        heap.initialize(builder.offset(frame, slot.offset), slot.representation, value, slot.aliasGroup)

    private fun load(builder: MirBuilder, heap: HeapEmitter, frame: Int, slot: FieldSlot): Int =
        heap.load(builder.offset(frame, slot.offset), slot.representation, slot.aliasGroup)

    companion object {
        const val LABEL = "label"
    }
}
