package gg.sona.sora.lower.flattening

import gg.sona.sora.lower.AliasGroup
import gg.sona.sora.lower.Constructions
import gg.sona.sora.lower.FieldSlot
import gg.sona.sora.lower.Representation
import gg.sona.sora.lower.RuntimeSymbols
import gg.sona.sora.lower.ValueKind
import gg.sona.sora.mir.MemoryFlag
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirType

internal class FlatEmitter(private val target: MirFunction, private val builder: MirBuilder, private val layouts: FlatLayouts, private val runtime: RuntimeSymbols) {
    fun leavesOf(reference: Int, content: FlatContent): IntArray = content.shape.all.flatMap { slot ->
        layouts.field(slot.number)?.let { read(reference, it).asList() } ?: listOf(load(reference, layouts.slot(slot), Constructions.CONSTRUCTED, 0))
    }.toIntArray()

    fun read(holder: Int, field: FlatField): IntArray =
        if (field.isWord) wordOf(field).split(load(holder, field.slot, field.stability, MemoryFlag.UNDIVIDED))
        else IntArray(field.slot.parts.size) { load(holder, field.slot.parts[it], field.stability, 0) }

    fun write(holder: Int, field: FlatField, leaves: IntArray) {
        if (field.isWord) store(holder, field.slot, wordOf(field).join(leaves), MemoryFlag.UNDIVIDED)
        else field.slot.parts.forEachIndexed { index, part -> store(holder, part, leaves[index], 0) }
    }

    fun box(content: FlatContent, leaves: IntArray): Int {
        val result = builder.call(runtime.create, MirType.REF, builder.globalAddress(content.type), builder.const(MirType.I64, layouts.sizeOf(content).toLong()))
        for (slot in content.shape.all) {
            val own = leaves.sliceArray(layouts.rangeOf(content, slot.number))
            layouts.field(slot.number)?.let { write(result, it, own) } ?: store(result, layouts.slot(slot), own.single(), 0)
        }
        return result
    }

    fun zero(leaf: Representation): Int = if (leaf.isReference || leaf.kind == ValueKind.POINTER) builder.nullRef(leaf.type) else builder.const(leaf.type, 0)

    fun pack(leaves: IntArray): Int = builder.pack(IntArray(leaves.size) { if (target.type(leaves[it]) == MirType.REF) builder.encode(leaves[it]) else leaves[it] })

    fun unpack(call: Int, content: FlatContent): IntArray {
        val leaves = layouts.leavesOf(content)
        return IntArray(leaves.size) { index ->
            if (leaves[index].isReference) builder.decode(builder.extract(call, index, MirType.NARROW)) else builder.extract(call, index, leaves[index].type)
        }
    }

    private fun wordOf(field: FlatField) = FlatWord(builder, layouts.leavesOf(field.content))

    private fun load(holder: Int, slot: FieldSlot, stability: Int, flags: Int): Int {
        val representation = slot.representation
        val type = if (representation.isReference) MirType.NARROW else representation.type
        val value = builder.load(type, address(holder, slot), representation.alignment, AliasGroup.mask(slot.aliasGroup) or flags)
        target.keepStable(value, stability)
        return if (representation.isReference) builder.decode(value) else value
    }

    private fun store(holder: Int, slot: FieldSlot, value: Int, flags: Int) {
        val stored = if (slot.representation.isReference) builder.encode(value) else value
        builder.store(address(holder, slot), stored, slot.representation.alignment, AliasGroup.mask(slot.aliasGroup) or flags)
    }

    private fun address(holder: Int, slot: FieldSlot): Int = builder.offset(holder, slot.offset, slot.number)
}
