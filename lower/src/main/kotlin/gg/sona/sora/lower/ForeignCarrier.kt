package gg.sona.sora.lower

import gg.sona.sora.mir.MirType

internal class ForeignCarrier(val mode: ForeignMode, val types: List<MirType>) {
    val returned: MirType
        get() = when (types) {
            listOf(MirType.I64, MirType.I64) -> MirType.I64_I64
            listOf(MirType.I64, MirType.F64) -> MirType.I64_F64
            listOf(MirType.F64, MirType.I64) -> MirType.F64_I64
            listOf(MirType.F64, MirType.F64) -> MirType.F64_F64
            else -> types.single()
        }

    companion object {
        val POINTER = ForeignCarrier(ForeignMode.POINTER, listOf(MirType.PTR))
        val COPY = ForeignCarrier(ForeignMode.COPY, listOf(MirType.PTR))

        fun direct(vararg types: MirType): ForeignCarrier = ForeignCarrier(ForeignMode.DIRECT, types.asList())

        fun of(type: ForeignType): ForeignCarrier = direct(type.stored)
    }
}
