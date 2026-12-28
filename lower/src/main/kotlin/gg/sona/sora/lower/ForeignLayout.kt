package gg.sona.sora.lower

internal class ForeignLayout(val size: Long, val alignment: Long) {
    val stackAlignment: Int get() = maxOf(Long.SIZE_BYTES, Math.toIntExact(alignment))
}
