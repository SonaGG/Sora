package gg.sona.sora.lower

import gg.sona.sora.mir.MemoryFlag

internal object AliasGroup {
    const val TYPE = 1
    const val STATE = 2
    const val THREAD = 3
    const val LENGTH = 4
    const val BOX = 5
    const val INITIALIZATION = 6
    const val NATIVE = 7
    private const val FIRST_ELEMENT = 8
    private const val FIRST_FIELD = 32

    fun elements(kind: ValueKind): Int = FIRST_ELEMENT + kind.ordinal

    fun field(owner: String, offset: Int): Int =
        FIRST_FIELD + ((owner.hashCode() * 31 + offset) and Int.MAX_VALUE) % (MemoryFlag.ALIAS_LIMIT - FIRST_FIELD)

    fun mask(group: Int): Int = group shl MemoryFlag.ALIAS_SHIFT
}
