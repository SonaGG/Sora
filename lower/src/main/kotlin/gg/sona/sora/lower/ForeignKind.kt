package gg.sona.sora.lower

internal enum class ForeignKind {
    VALUE,
    ENUMERATION,
    STRUCTURE,
    REFERENCE,
    TEXT,
    WIDE_TEXT,
    OBJECT,
    BLOCK,
    ;

    val isManaged: Boolean get() = this == OBJECT || this == BLOCK
}
