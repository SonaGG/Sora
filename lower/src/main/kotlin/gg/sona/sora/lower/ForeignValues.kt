package gg.sona.sora.lower

import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal object ForeignValues {
    fun checked(representation: Representation): Representation {
        if (representation.isReference || representation == Representation.NOTHING) {
            throw UnsupportedFeatureException("Kotlin object in a C function type")
        }
        return representation
    }

    fun stored(representation: Representation): Representation =
        if (representation.kind == ValueKind.BOOLEAN) Representation.BYTE else representation

    fun stored(signature: Signature) = Signature(signature.parameters.map(::stored), stored(signature.result))

    fun export(builder: MirBuilder, value: Int, representation: Representation): Int =
        if (representation.kind == ValueKind.BOOLEAN) builder.convert(MirOp.ZEXT, value, MirType.I8) else value

    fun import(builder: MirBuilder, value: Int, representation: Representation): Int =
        if (representation.kind == ValueKind.BOOLEAN) builder.compare(IntPredicate.NE, value, builder.const(MirType.I8, 0)) else value
}
