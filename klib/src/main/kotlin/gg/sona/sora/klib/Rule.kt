package gg.sona.sora.klib

internal object Rule {
    private const val SLOT_SHIFT = 8
    private const val TARGET_SHIFT = 16
    private const val BYTE_MASK = 0xFF

    fun pack(action: Int, slot: Int, target: Int): Int = action or (slot shl SLOT_SHIFT) or (target shl TARGET_SHIFT)

    fun action(rule: Int): Int = rule and BYTE_MASK

    fun slot(rule: Int): Int = rule ushr SLOT_SHIFT and BYTE_MASK

    fun target(rule: Int): Int = rule ushr TARGET_SHIFT
}
