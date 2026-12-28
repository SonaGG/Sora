package gg.sona.sora.lower

import gg.sona.sora.mir.MirGlobal
import gg.sona.sora.mir.Relocation
import gg.sona.sora.mir.RelocationKind
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class Statics(private val program: ProgramLowering) {
    private val roots = ArrayList<Int>()

    fun instance(name: String, typeInfo: Int, shape: ClassShape): Int {
        val layout = shape.layout
        val bytes = ByteBuffer.allocate(layout.instanceSize).order(ByteOrder.LITTLE_ENDIAN)
        val holdsReferences = layout.referenceOffsets.isNotEmpty()
        if (holdsReferences) bytes.putInt(Int.SIZE_BYTES, UNLOGGED)
        for (slot in shape.own) {
            val constant = slot.declaration?.constant ?: continue
            if (constant.isStorable(slot.representation)) store(bytes, slot, constant.bits)
        }
        val relocations = listOf(Relocation(0, typeInfo, RelocationKind.GLOBAL_32))
        val index = program.module.add(
            MirGlobal(name, bytes.array(), ObjectLayout.ALIGNMENT, shape.own.isEmpty(), isExported = false, relocations, isObject = true),
        )
        if (holdsReferences) roots.add(index)
        return index
    }

    fun flag(name: String): Int =
        program.module.add(MirGlobal("initialized:$name", ByteArray(1), alignment = 1, isConstant = false, isExported = false))

    fun complete() {
        if (roots.isEmpty()) return
        val bytes = ByteBuffer.allocate((roots.size + 1) * Int.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN).putInt(roots.size)
        val relocations = roots.mapIndexed { index, root -> Relocation((index + 1) * Int.SIZE_BYTES, root, RelocationKind.GLOBAL_32) }
        program.module.add(MirGlobal(TABLE, bytes.array(), Int.SIZE_BYTES, isConstant = true, isExported = true, relocations))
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
        const val TABLE = "sora_static_objects"
        const val UNLOGGED = 2
    }
}
