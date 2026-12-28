package gg.sona.sora.compiler

import java.lang.foreign.MemorySegment
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.HexFormat

internal class ContentKey(kind: String) {
    private val digest = MessageDigest.getInstance("SHA-256")

    init {
        add(kind)
    }

    fun add(text: String): ContentKey = apply {
        val bytes = text.encodeToByteArray()
        add(bytes.size.toLong())
        digest.update(bytes)
    }

    fun add(value: Long): ContentKey = apply {
        for (shift in 0..<Long.SIZE_BITS step Byte.SIZE_BITS) digest.update((value ushr shift).toByte())
    }

    fun add(content: MemorySegment): ContentKey = apply {
        add(content.byteSize())
        digest.update(content.asByteBuffer())
    }

    fun add(file: Path): ContentKey = apply {
        add(Files.size(file))
        val buffer = ByteArray(BUFFER_SIZE)
        Files.newInputStream(file).use { input ->
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
    }

    fun finish(): String = HexFormat.of().formatHex(digest.digest())

    private companion object {
        const val BUFFER_SIZE = 1 shl 20
    }
}
