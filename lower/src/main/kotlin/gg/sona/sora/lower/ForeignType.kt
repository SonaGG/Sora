package gg.sona.sora.lower

import gg.sona.sora.mir.MirType

internal class ForeignType(
    val kind: ForeignKind,
    val representation: Representation,
    val declaration: Declaration? = null,
    val layout: ForeignLayout? = null,
) {
    val managed: Representation get() = if (kind == ForeignKind.VALUE) representation else Representation.REFERENCE

    val stored: MirType get() = ForeignValues.stored(representation).type

    companion object {
        fun register(size: Long): MirType = when (size) {
            1L -> MirType.I8
            2L -> MirType.I16
            4L -> MirType.I32
            else -> MirType.I64
        }
    }
}
