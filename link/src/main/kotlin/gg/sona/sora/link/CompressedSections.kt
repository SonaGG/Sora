package gg.sona.sora.link

import java.nio.ByteBuffer
import java.nio.ByteOrder

internal object CompressedSections {
    private const val ELF_MAGIC = 0x464C457F
    private const val ARCHIVE_MAGIC = "!<arch>\n"
    private const val MEMBER_HEADER_SIZE = 60
    private const val MEMBER_SIZE = 48
    private const val MEMBER_SIZE_LENGTH = 10
    private const val ELF_HEADER_SIZE = 64
    private const val SECTION_TABLE = 40
    private const val SECTION_ENTRY_SIZE = 58
    private const val SECTION_COUNT = 60
    private const val SECTION_FLAGS = 8
    private const val COMPRESSED = 0x800L
    private const val EXCLUDED = 0x80000000L

    fun exclude(archive: ByteBuffer): ByteBuffer {
        val bytes = archive.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        if (!text(bytes, 0, minOf(ARCHIVE_MAGIC.length, bytes.limit())).startsWith(ARCHIVE_MAGIC)) return archive
        val compressed = members(bytes).flatMap { flags(bytes, it) }.filter { bytes.getLong(it) and COMPRESSED != 0L }.toList()
        if (compressed.isEmpty()) return archive
        val copy = ByteBuffer.allocate(bytes.limit()).order(ByteOrder.LITTLE_ENDIAN).put(0, bytes, 0, bytes.limit())
        for (position in compressed) copy.putLong(position, copy.getLong(position) or EXCLUDED)
        return copy
    }

    private fun members(bytes: ByteBuffer): Sequence<Int> = sequence {
        var member = ARCHIVE_MAGIC.length
        while (member + MEMBER_HEADER_SIZE <= bytes.limit()) {
            val size = text(bytes, member + MEMBER_SIZE, MEMBER_SIZE_LENGTH).trim().toInt()
            val start = member + MEMBER_HEADER_SIZE
            if (size >= ELF_HEADER_SIZE && bytes.getInt(start) == ELF_MAGIC) yield(start)
            member = start + size + size % 2
        }
    }

    private fun flags(bytes: ByteBuffer, start: Int): Sequence<Int> {
        val table = start + bytes.getLong(start + SECTION_TABLE).toInt()
        val entrySize = bytes.getShort(start + SECTION_ENTRY_SIZE).toInt()
        val count = bytes.getShort(start + SECTION_COUNT).toUShort().toInt()
        return (0..<count).asSequence().map { table + it * entrySize + SECTION_FLAGS }
    }

    private fun text(bytes: ByteBuffer, start: Int, length: Int): String =
        ByteArray(length).also { bytes.get(start, it) }.decodeToString()
}
