package gg.sona.sora.lower

import gg.sona.sora.mir.MirType

enum class Representation(val type: MirType, val className: String? = null) {
    BOOLEAN(MirType.I1, "Boolean"),
    CHAR(MirType.I16, "Char"),
    BYTE(MirType.I8, "Byte"),
    SHORT(MirType.I16, "Short"),
    INT(MirType.I32, "Int"),
    LONG(MirType.I64, "Long"),
    FLOAT(MirType.F32, "Float"),
    DOUBLE(MirType.F64, "Double"),
    UNIT(MirType.VOID, "Unit"),
    NOTHING(MirType.VOID, "Nothing"),
    REFERENCE(MirType.REF),
    ;

    val isPrimitive: Boolean get() = this < UNIT

    val isValue: Boolean get() = isPrimitive || this == REFERENCE

    val isFloating: Boolean get() = this == FLOAT || this == DOUBLE

    val size: Int
        get() = when (type) {
            MirType.I1, MirType.I8 -> 1
            MirType.I16 -> 2
            MirType.I32, MirType.F32, MirType.REF -> 4
            MirType.I64, MirType.F64 -> 8
            MirType.VOID, MirType.PTR -> 0
        }
}
