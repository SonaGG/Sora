package gg.sona.sora.lower

import gg.sona.sora.mir.MirType
import gg.sona.sora.mir.ParameterCopy

internal class ForeignPassing(val parameters: List<ForeignCarrier>, val result: ForeignCarrier) {
    val hasTarget: Boolean get() = result.mode == ForeignMode.POINTER

    fun parameterTypes(): List<MirType> = target() + parameters.flatMap { it.types }

    fun copies(types: List<ForeignType>): List<ParameterCopy> {
        var index = target().size
        val copies = ArrayList<ParameterCopy>()
        parameters.forEachIndexed { position, carrier ->
            if (carrier.mode == ForeignMode.COPY) {
                val layout = checkNotNull(types[position].layout)
                copies.add(ParameterCopy(index, Math.toIntExact(layout.size), layout.stackAlignment))
            }
            index += carrier.types.size
        }
        return copies
    }

    private fun target(): List<MirType> = if (hasTarget) result.types else emptyList()
}
