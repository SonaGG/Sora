package gg.sona.sora.lower

import gg.sona.sora.klib.ConstKind

internal class ConstantValue(val kind: ConstKind, val bits: Long) {
    fun isImmediate(representation: Representation): Boolean =
        representation.isPrimitive || kind == ConstKind.NULL || kind == ConstKind.STRING

    fun isStorable(representation: Representation): Boolean = representation.isPrimitive || kind == ConstKind.NULL
}
