package gg.sona.sora.lower

import gg.sona.sora.mir.MirType

data class Representation(
    val kind: ValueKind,
    val valueClass: Declaration? = null,
    val isNullable: Boolean = false,
    val parts: List<Representation> = emptyList(),
) {
    val type: MirType get() = kind.type

    val size: Int get() = kind.size

    val alignment: Int get() = kind.alignment

    val isPrimitive: Boolean get() = kind < ValueKind.UNIT

    val isReference: Boolean get() = kind == ValueKind.REFERENCE

    val isTuple: Boolean get() = kind == ValueKind.TUPLE

    val isValue: Boolean get() = isPrimitive || isReference || isTuple

    val leaves: List<Representation> get() = if (isTuple) parts else listOf(this)

    val isFloating: Boolean get() = kind == ValueKind.FLOAT || kind == ValueKind.DOUBLE

    val isPlain: Boolean get() = valueClass == null

    companion object {
        val BOOLEAN = Representation(ValueKind.BOOLEAN)
        val CHAR = Representation(ValueKind.CHAR)
        val BYTE = Representation(ValueKind.BYTE)
        val SHORT = Representation(ValueKind.SHORT)
        val INT = Representation(ValueKind.INT)
        val LONG = Representation(ValueKind.LONG)
        val FLOAT = Representation(ValueKind.FLOAT)
        val DOUBLE = Representation(ValueKind.DOUBLE)
        val POINTER = Representation(ValueKind.POINTER)
        val UNIT = Representation(ValueKind.UNIT)
        val NOTHING = Representation(ValueKind.NOTHING)
        val REFERENCE = Representation(ValueKind.REFERENCE)
    }
}
