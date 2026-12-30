package gg.sona.sora.lower

import gg.sona.sora.mir.MirType

internal data class Signature(val parameters: List<Representation>, val result: Representation) {
    val types: List<MirType> get() = parameters.flatMap { it.leaves }.map { it.type }

    val results: List<MirType> get() = result.parts.map { if (it.isReference) MirType.NARROW else it.type }
}
