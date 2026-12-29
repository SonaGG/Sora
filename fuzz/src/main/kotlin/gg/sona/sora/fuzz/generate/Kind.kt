package gg.sona.sora.fuzz.generate

enum class Kind(val typeName: String) {
    INT("Int"),
    LONG("Long"),
    DOUBLE("Double"),
    BYTE("Byte"),
    SHORT("Short"),
    FLOAT("Float"),
    UINT("UInt"),
    ULONG("ULong"),
    UBYTE("UByte"),
    USHORT("UShort"),
    CHAR("Char"),
    BOOLEAN("Boolean"),
    STRING("String"),
    ANY("Any"),
    LIST("List"),
    MUTABLE_LIST("MutableList"),
    ARRAY("Array"),
    MAP("MutableMap"),
    BOX("Box"),
    CLASS(""),
    FUNCTION(""),
    ;

    val isNumeric: Boolean get() = this <= USHORT

    val isInteger: Boolean get() = isNumeric && !isFloating

    val isFloating: Boolean get() = this == DOUBLE || this == FLOAT

    val isUnsigned: Boolean get() = this in UINT..USHORT

    val isNarrow: Boolean get() = this == BYTE || this == SHORT || this == UBYTE || this == USHORT

    val isPrimitive: Boolean get() = this <= BOOLEAN

    val isScalar: Boolean get() = this <= STRING
}
