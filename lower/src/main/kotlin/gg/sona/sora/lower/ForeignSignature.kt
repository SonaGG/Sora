package gg.sona.sora.lower

internal class ForeignSignature(val parameters: List<ForeignType>, val result: ForeignType) {
    val carried: Signature
        get() {
            val target = if (result.isIndirect) listOf(Representation.POINTER) else emptyList()
            return Signature(target + parameters.map { it.carrier }, result.carrier)
        }
}
