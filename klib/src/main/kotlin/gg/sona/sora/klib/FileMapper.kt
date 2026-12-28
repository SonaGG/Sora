package gg.sona.sora.klib

import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.nio.channels.FileChannel
import java.nio.file.Path
import java.nio.file.StandardOpenOption

internal object FileMapper {
    fun map(path: Path, arena: Arena): MemorySegment = FileChannel.open(path, StandardOpenOption.READ).use {
        it.map(FileChannel.MapMode.READ_ONLY, 0, it.size(), arena)
    }

    fun read(path: Path, arena: Arena): MemorySegment = FileChannel.open(path, StandardOpenOption.READ).use {
        val content = arena.allocate(it.size())
        val buffer = content.asByteBuffer()
        while (buffer.hasRemaining() && it.read(buffer) >= 0) continue
        if (buffer.hasRemaining()) throw MalformedKlibException("$path was truncated while it was read")
        content.asReadOnly()
    }
}
