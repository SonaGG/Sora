package gg.sona.sora.lower

import gg.sona.sora.mir.MirGlobal
import gg.sona.sora.mir.Relocation
import gg.sona.sora.mir.RelocationKind
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ObjectLayout(
    val name: String,
    val instanceSize: Int,
    val referenceOffsets: List<Int> = emptyList(),
    val elementSize: Int = 0,
    val elementsAreReferences: Boolean = false,
) {
    fun typeInfo(id: Int = 0, methods: List<Int> = emptyList(), symbol: String? = null): MirGlobal {
        val words = methods.size + referenceOffsets.size
        val bytes = ByteBuffer.allocate(TABLE_OFFSET + words * Int.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        bytes.putInt(id).putInt(instanceSize).putInt(elementSize)
        bytes.putInt(if (elementsAreReferences) 1 else 0).putInt(referenceOffsets.size).putInt(methods.size)
        repeat(methods.size) { bytes.putInt(0) }
        referenceOffsets.forEach(bytes::putInt)
        val relocations = methods.withIndex().filter { it.value != NO_METHOD }.map { (slot, function) ->
            Relocation(TABLE_OFFSET + slot * Int.SIZE_BYTES, function, RelocationKind.FUNCTION_32)
        }
        return MirGlobal(symbol ?: "type:$name", bytes.array(), ALIGNMENT, isConstant = true, isExported = symbol != null, relocations)
    }

    companion object {
        const val ALIGNMENT = 8
        const val HEADER_SIZE = 8
        const val TABLE_OFFSET = 24
        const val NO_METHOD = -1
    }
}
