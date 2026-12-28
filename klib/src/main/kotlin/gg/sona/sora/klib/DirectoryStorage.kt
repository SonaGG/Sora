package gg.sona.sora.klib

import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import kotlin.io.path.isRegularFile
import kotlin.io.path.relativeTo

internal class DirectoryStorage(
    private val root: Path,
    private val isDetached: Boolean = false,
    private val arena: Arena = if (isDetached) Arena.ofAuto() else Arena.ofShared(),
) : KlibStorage {
    private val segments = ConcurrentHashMap<String, MemorySegment>()

    override fun find(path: String): MemorySegment? =
        if (contains(path)) segments.computeIfAbsent(path) { load(root.resolve(it)) } else null

    override fun contains(path: String): Boolean = root.resolve(path).isRegularFile()

    override fun list(directory: String): List<String> {
        val start = root.resolve(directory)
        if (!Files.isDirectory(start)) return emptyList()
        return Files.walk(start).use { paths ->
            paths.filter { it.isRegularFile() }.map { it.relativeTo(start).joinToString("/") }.sorted().toList()
        }
    }

    override fun close() {
        if (!isDetached) arena.close()
    }

    private fun load(file: Path): MemorySegment = if (isDetached) FileMapper.read(file, arena) else FileMapper.map(file, arena)

    override fun toString(): String = root.toString()
}
