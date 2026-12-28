package gg.sona.sora.klib

@JvmInline
value class TypeProjection(val code: Int) {
    val isStar: Boolean get() = code and VARIANCE_MASK == 0

    val type: Int get() = code ushr VARIANCE_BITS

    val variance: Variance get() = when (code and VARIANCE_MASK) {
        1 -> Variance.INVARIANT
        2 -> Variance.IN
        3 -> Variance.OUT
        else -> error("A star projection has no variance")
    }

    private companion object {
        const val VARIANCE_BITS = 2
        const val VARIANCE_MASK = 3
    }
}
