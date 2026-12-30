package gg.sona.sora.lower.ownership

internal enum class Mode {
    ORDINARY,
    RECEIVER,
    SHARED,
    EXCLUSIVE,
    OWNED,
    ;

    val isBorrow: Boolean get() = this == SHARED || this == EXCLUSIVE
}
