package gg.sona.sora.lower

import gg.sona.sora.mir.MirType

internal class ForeignType(
    val kind: ForeignKind,
    val representation: Representation,
    val declaration: Declaration? = null,
    val layout: ForeignLayout? = null,
    val block: ForeignSignature? = null,
    val acceptsNull: Boolean = true,
    val isOwned: Boolean = false,
) {
    val managed: Representation get() = if (kind == ForeignKind.VALUE) representation else Representation.REFERENCE

    val stored: MirType get() = ForeignValues.stored(representation).type

    val key: List<Any?> get() = listOf(kind, representation, declaration, acceptsNull, isOwned, block?.key)

    val isReceiver: Boolean get() = this === RECEIVER || this === CONSUMED_RECEIVER

    fun owned(): ForeignType = ForeignType(kind, representation, declaration, layout, block, acceptsNull, isOwned = true)

    companion object {
        val ADDRESS = ForeignType(ForeignKind.VALUE, Representation.POINTER)
        val ANY = ForeignType(ForeignKind.OBJECT, Representation.POINTER)
        val RECEIVER = ForeignType(ForeignKind.OBJECT, Representation.POINTER)
        val CONSUMED_RECEIVER = RECEIVER.owned()

        fun register(size: Long): MirType = when (size) {
            1L -> MirType.I8
            2L -> MirType.I16
            4L -> MirType.I32
            else -> MirType.I64
        }
    }
}
