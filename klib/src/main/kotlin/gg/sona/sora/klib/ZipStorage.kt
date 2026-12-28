package gg.sona.sora.klib

import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.CRC32
import java.util.zip.DataFormatException
import java.util.zip.Inflater

internal class ZipStorage(private val path: Path, private val isDetached: Boolean = false) : KlibStorage {
    private val arena = if (isDetached) Arena.ofAuto() else Arena.ofShared()
    private val archive: MemorySegment
    private val directory: ZipDirectory
    private val entries: Map<String, ZipEntryInfo>
    private val segments = ConcurrentHashMap<String, MemorySegment>()

    init {
        try {
            archive = if (isDetached) FileMapper.read(path, arena) else FileMapper.map(path, arena)
            directory = ZipDirectory(archive)
            entries = directory.read()
        } catch (failure: Throwable) {
            close()
            throw failure
        }
    }

    override fun find(path: String): MemorySegment? {
        val entry = entries[path] ?: return null
        return segments.computeIfAbsent(path) { load(it, entry) }
    }

    override fun contains(path: String): Boolean = path in entries

    override fun list(directory: String): List<String> {
        val prefix = "$directory/"
        return entries.keys.filter { it.startsWith(prefix) }.map { it.removePrefix(prefix) }.sorted()
    }

    override fun close() {
        if (!isDetached) arena.close()
    }

    override fun toString(): String = path.toString()

    private fun load(name: String, entry: ZipEntryInfo): MemorySegment {
        val start = directory.dataOffset(entry)
        if (entry.compressedSize > archive.byteSize() - start) throw MalformedKlibException("Zip entry $name of $path is truncated")
        val data = archive.asSlice(start, entry.compressedSize.toLong())
        return when (entry.method) {
            STORED -> data
            DEFLATED -> inflate(name, data, entry)
            else -> throw MalformedKlibException("Zip entry $name of $path uses unsupported method ${entry.method}")
        }
    }

    private fun inflate(name: String, data: MemorySegment, entry: ZipEntryInfo): MemorySegment {
        if (entry.size > (entry.compressedSize + 1L) * MAX_RATIO) throw MalformedKlibException("Zip entry $name of $path has an invalid size")
        val target = arena.allocate(entry.size.toLong())
        val inflater = Inflater(true)
        try {
            inflater.setInput(data.asByteBuffer())
            val output = target.asByteBuffer()
            while (output.hasRemaining() && inflater.inflate(output) > 0) continue
            if (output.hasRemaining()) throw MalformedKlibException("Zip entry $name of $path is shorter than ${entry.size} bytes")
        } catch (failure: DataFormatException) {
            throw MalformedKlibException("Zip entry $name of $path is corrupt", failure)
        } finally {
            inflater.end()
        }
        val checksum = CRC32().apply { update(target.asByteBuffer()) }.value.toInt()
        if (checksum != entry.checksum) throw MalformedKlibException("Zip entry $name of $path has a wrong checksum")
        return target.asReadOnly()
    }

    private companion object {
        const val STORED = 0
        const val DEFLATED = 8
        const val MAX_RATIO = 1032
    }
}
