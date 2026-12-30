package gg.sona.sora.lower

import gg.sona.sora.mir.MirType

enum class ValueKind(val type: MirType, val size: Int, val className: String? = null) {
    BOOLEAN(MirType.I1, 1, "Boolean"),
    CHAR(MirType.I16, 2, "Char"),
    BYTE(MirType.I8, 1, "Byte"),
    SHORT(MirType.I16, 2, "Short"),
    INT(MirType.I32, 4, "Int"),
    LONG(MirType.I64, 8, "Long"),
    FLOAT(MirType.F32, 4, "Float"),
    DOUBLE(MirType.F64, 8, "Double"),
    POINTER(MirType.PTR, 8),
    VECTOR(MirType.V128, 16),
    UNIT(MirType.VOID, 0, "Unit"),
    NOTHING(MirType.VOID, 0, "Nothing"),
    REFERENCE(MirType.REF, 4),
    TUPLE(MirType.TUPLE, 0),
    ;

    val alignment: Int get() = minOf(size, Long.SIZE_BYTES)
}
