package gg.sona.sora.klib

import java.lang.foreign.MemorySegment

class KlibResource internal constructor(val name: String, load: () -> MemorySegment) {
    val content: MemorySegment by lazy(load)
}
