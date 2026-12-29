package gg.sona.sora.lower

import gg.sona.sora.mir.MirGlobal
import gg.sona.sora.mir.Relocation
import gg.sona.sora.mir.RelocationKind
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class Statics(private val program: ProgramLowering) {
    private val roots = ArrayList<Int>()
    private val references = ArrayList<Relocation>()

    fun instance(
        name: String,
        typeInfo: Int,
        shape: ClassShape,
        values: Map<FieldSlot, StaticValue> = emptyMap(),
        storesConstants: Boolean = true,
        isFrozen: Boolean = false,
    ): Int {
        val layout = shape.layout
        val bytes = ByteBuffer.allocate(layout.instanceSize).order(ByteOrder.LITTLE_ENDIAN)
        if (storesConstants) for (slot in shape.all) {
            val constant = slot.declaration?.constant ?: continue
            if (constant.isStorable(slot.representation)) store(bytes, slot, constant.bits)
        }
        for ((slot, value) in values) if (!slot.representation.isReference) store(bytes, slot, value.bits)
        val targets = values.filter { (slot, value) -> slot.representation.isReference && !value.isNull }.map { (slot, value) -> slot.offset to value.bits.toInt() }
        val isConstant = isFrozen || shape.all.isEmpty() && targets.isEmpty()
        return add(name, bytes, typeInfo, targets, layout.referenceOffsets.isNotEmpty(), isConstant, isFrozen)
            .also { program.fields.store(it, shape, values.filterValues { value -> !value.isNull }.map { (slot, value) -> slot.offset to value.bits.toInt() }.toMap()) }
    }

    fun array(name: String, elements: List<Int?>): Int {
        val type = ArrayType.Array
        val bytes = arrayBytes(type, elements.size)
        val targets = elements.mapIndexedNotNull { index, element -> element?.let { type.dataOffset + index * Int.SIZE_BYTES to it } }
        return add(name, bytes, program.classes.array(type).typeInfo, targets, holdsReferences = true, isConstant = elements.isEmpty())
    }

    fun numbers(name: String, elements: List<Int>): Int {
        val type = ArrayType.IntArray
        val bytes = arrayBytes(type, elements.size)
        elements.forEachIndexed { index, element -> bytes.putInt(type.dataOffset + index * Int.SIZE_BYTES, element) }
        return add(name, bytes, program.classes.array(type).typeInfo, emptyList(), holdsReferences = false, isConstant = false)
    }

    private fun arrayBytes(type: ArrayType, count: Int): ByteBuffer {
        val size = type.dataOffset + count * Int.SIZE_BYTES + ObjectLayout.ALIGNMENT - 1 and -ObjectLayout.ALIGNMENT
        return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN).putInt(ArrayType.LENGTH_OFFSET, count)
    }

    fun reserve(name: String, content: EvaluatedObject): Int {
        val slots = content.shape?.all.orEmpty()
        val holdsReferences = content.array?.element?.isReference ?: slots.any { it.representation.isReference }
        val isFrozen = content.array == null && !holdsReferences && slots.all { it.declaration?.field?.isFinal == true }
        return add(name, content.bytes, content.type, emptyList(), holdsReferences, isFrozen, isFrozen)
    }

    fun fill(global: Int, content: EvaluatedObject, targets: Map<Int, Int>) {
        val old = program.module.globals[global]
        val relocations = old.relocations.filter { it.offset == 0 } + targets.toSortedMap().map { (offset, target) -> Relocation(offset, target, RelocationKind.GLOBAL_32) }
        val bytes = content.bytes.array()
        program.module.replace(global, MirGlobal(old.name, bytes, old.alignment, old.isConstant, old.isExported, relocations, old.isObject, old.hasIdentity))
        references.removeAll { it.target == global }
        targets.keys.mapTo(references) { Relocation(it, global) }
        content.shape?.let { program.fields.store(global, it, targets) }
    }

    fun flag(name: String): Int =
        program.module.add(MirGlobal("initialized:$name", ByteArray(Int.SIZE_BYTES), Int.SIZE_BYTES, isConstant = false, isExported = false))

    fun complete() {
        table(ROOTS, roots.map { Relocation(0, it) })
        table(REFERENCES, references)
    }

    private fun add(
        name: String,
        bytes: ByteBuffer,
        typeInfo: Int,
        targets: List<Pair<Int, Int>>,
        holdsReferences: Boolean,
        isConstant: Boolean,
        hasIdentity: Boolean = false,
    ): Int {
        if (holdsReferences) bytes.putInt(Int.SIZE_BYTES, UNLOGGED)
        val fields = targets.sortedBy { it.first }.map { (offset, target) -> Relocation(offset, target, RelocationKind.GLOBAL_32) }
        val relocations = listOf(Relocation(0, typeInfo, RelocationKind.GLOBAL_32)) + fields
        val index = program.module.add(
            MirGlobal(name, bytes.array(), ObjectLayout.ALIGNMENT, isConstant, isExported = false, relocations, isObject = true, hasIdentity),
        )
        if (holdsReferences) roots.add(index)
        targets.mapTo(references) { (offset, _) -> Relocation(offset, index) }
        return index
    }

    private fun table(name: String, entries: List<Relocation>) {
        if (entries.isEmpty()) return
        val bytes = ByteBuffer.allocate((entries.size + 1) * Int.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN).putInt(entries.size)
        for (entry in entries) bytes.putInt(entry.offset)
        val relocations = entries.mapIndexed { index, entry -> Relocation((index + 1) * Int.SIZE_BYTES, entry.target, RelocationKind.GLOBAL_32) }
        program.module.add(MirGlobal(name, bytes.array(), Int.SIZE_BYTES, isConstant = true, isExported = true, relocations))
    }

    private fun store(bytes: ByteBuffer, slot: FieldSlot, bits: Long) {
        when (slot.representation.size) {
            1 -> bytes.put(slot.offset, bits.toByte())
            2 -> bytes.putShort(slot.offset, bits.toShort())
            4 -> bytes.putInt(slot.offset, bits.toInt())
            else -> bytes.putLong(slot.offset, bits)
        }
    }

    private companion object {
        const val ROOTS = "sora_static_objects"
        const val REFERENCES = "sora_static_references"
        const val UNLOGGED = 2
    }
}
