package gg.sona.sora.lower

import gg.sona.sora.mir.MirGlobal
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ObjectLayout(
    val name: String,
    val instanceSize: Int,
    val referenceOffsets: List<Int> = emptyList(),
    val elementSize: Int = 0,
    val elementsAreReferences: Boolean = false,
) {
    fun typeInfo(): MirGlobal {
        val bytes = ByteBuffer.allocate(FIXED_SIZE + referenceOffsets.size * Int.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        bytes.putInt(instanceSize).putInt(elementSize)
        bytes.putInt(if (elementsAreReferences) 1 else 0).putInt(referenceOffsets.size)
        referenceOffsets.forEach(bytes::putInt)
        return MirGlobal("type:$name", bytes.array(), ALIGNMENT, isConstant = true, isExported = false)
    }

    companion object {
        const val ALIGNMENT = 8
        const val HEADER_SIZE = 8
        private const val FIXED_SIZE = 16
    }
}
