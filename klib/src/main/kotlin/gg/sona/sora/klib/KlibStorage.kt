package gg.sona.sora.klib

import java.lang.foreign.MemorySegment

internal interface KlibStorage : AutoCloseable {
    fun find(path: String): MemorySegment?

    fun contains(path: String): Boolean

    fun list(directory: String): List<String>
}
