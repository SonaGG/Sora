package gg.sona.sora.interfaces

interface FrameHost {
    fun render(nanoseconds: Long): Int

    fun close()
}
