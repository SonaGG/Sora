package gg.sona.sora.codegen

import java.lang.foreign.Arena
import java.nio.channels.FileChannel
import java.nio.file.Path
import java.security.MessageDigest
import java.util.HexFormat
import java.util.stream.LongStream

internal object LibraryIdentity {
    private const val PART_SIZE = 4L * 1024 * 1024

    fun of(library: Path): String = Arena.ofShared().use { arena ->
        val content = FileChannel.open(library).use { it.map(FileChannel.MapMode.READ_ONLY, 0, it.size(), arena) }
        val parts = LongStream.range(0, (content.byteSize() + PART_SIZE - 1) / PART_SIZE).parallel().mapToObj { index ->
            val start = index * PART_SIZE
            val part = content.asSlice(start, minOf(PART_SIZE, content.byteSize() - start))
            digest().apply { update(part.asByteBuffer()) }.digest()
        }.toList()
        val digest = digest()
        parts.forEach(digest::update)
        HexFormat.of().formatHex(digest.digest())
    }

    private fun digest(): MessageDigest = MessageDigest.getInstance("SHA-256")
}
