package gg.sona.sora.lower

import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class EvaluatedObject(content: ByteArray, val type: Int, val shape: ClassShape?, val array: ArrayType?, val global: Int = NONE, val owner: Int = NONE) {
    val references = HashMap<Int, EvaluatedObject?>()
    val bytes: ByteBuffer = ByteBuffer.wrap(content).order(ByteOrder.LITTLE_ENDIAN)
    var isSealed = false

    val size: Int get() = bytes.capacity()

    fun slot(offset: Int): FieldSlot? = shape?.all?.firstOrNull { it.offset == offset }

    companion object {
        const val NONE = -1
    }
}
