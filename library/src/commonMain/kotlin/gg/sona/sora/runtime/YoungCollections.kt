package gg.sona.sora.runtime

public object YoungCollections {
    public val isSupported: Boolean get() = false
    public val count: Long get() = 0
    public val totalPauseNanoseconds: Long get() = 0
    public val longestPauseNanoseconds: Long get() = 0
    public val allocatedBytes: Long get() = 0
    public val survivingBytes: Long get() = 0

    public fun collect() {}

    @Suppress("UNUSED_PARAMETER")
    public fun reserve(bytes: Long) {}
}
