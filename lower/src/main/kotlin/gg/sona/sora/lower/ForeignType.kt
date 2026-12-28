package gg.sona.sora.lower

import gg.sona.sora.mir.MirType

internal class ForeignType(
    val kind: ForeignKind,
    val representation: Representation,
    val declaration: Declaration? = null,
    val layout: ForeignLayout? = null,
) {
    val managed: Representation get() = if (kind == ForeignKind.VALUE) representation else Representation.REFERENCE

    val isIndirect: Boolean get() = layout != null && layout.size !in REGISTER_SIZES

    val carrier: Representation
        get() = when {
            layout == null -> ForeignValues.stored(representation)
            isIndirect -> Representation.POINTER
            layout.size == 1L -> Representation.BYTE
            layout.size == 2L -> Representation.SHORT
            layout.size == 4L -> Representation.INT
            else -> Representation.LONG
        }

    val stored: MirType get() = carrier.type

    companion object {
        private val REGISTER_SIZES = setOf(1L, 2L, 4L, 8L)

        fun register(size: Long): MirType = when (size) {
            1L -> MirType.I8
            2L -> MirType.I16
            4L -> MirType.I32
            else -> MirType.I64
        }
    }
}
