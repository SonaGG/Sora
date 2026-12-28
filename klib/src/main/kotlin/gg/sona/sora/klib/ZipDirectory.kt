package gg.sona.sora.klib

import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout
import java.nio.ByteOrder

internal class ZipDirectory(private val archive: MemorySegment) {
    fun read(): Map<String, ZipEntryInfo> {
        val end = findEnd()
        var count = short(end + 10).toLong()
        var offset = int(end + 16).toLong() and UNSIGNED_INT
        if (count == ZIP64_COUNT || offset == UNSIGNED_INT) {
            val record = findZip64End(end)
            count = long(record + 32)
            offset = long(record + 48)
        }
        if (count < 0 || count > archive.byteSize() / ENTRY_SIZE) throw MalformedKlibException("Zip has invalid entry count $count")
        val entries = HashMap<String, ZipEntryInfo>(count.toInt() * 2)
        repeat(count.toInt()) { offset = readEntry(offset, entries) }
        return entries
    }

    fun dataOffset(entry: ZipEntryInfo): Long {
        expect(entry.headerOffset, LOCAL_SIGNATURE, LOCAL_HEADER_SIZE)
        return entry.headerOffset + LOCAL_HEADER_SIZE + short(entry.headerOffset + 26) + short(entry.headerOffset + 28)
    }

    private fun readEntry(offset: Long, entries: MutableMap<String, ZipEntryInfo>): Long {
        expect(offset, ENTRY_SIGNATURE, ENTRY_SIZE)
        val nameStart = offset + ENTRY_SIZE
        val nameEnd = nameStart + short(offset + 28)
        val end = nameEnd + short(offset + 30) + short(offset + 32)
        if (end > archive.byteSize()) throw MalformedKlibException("Zip entry at $offset is truncated")
        val name = StringDecoder.decode(archive.asSlice(nameStart, nameEnd - nameStart), 0, (nameEnd - nameStart).toInt())
        if (name.endsWith("/")) return end
        if (short(offset + 8) and ENCRYPTED != 0) throw MalformedKlibException("Zip entry $name is encrypted")
        val compressedSize = int(offset + 20)
        val size = int(offset + 24)
        if (compressedSize < 0 || size < 0) throw MalformedKlibException("Zip entry $name exceeds ${Int.MAX_VALUE} bytes")
        entries[name] = ZipEntryInfo(short(offset + 10), compressedSize, size, int(offset + 16), int(offset + 42).toLong() and UNSIGNED_INT)
        return end
    }

    private fun findEnd(): Long {
        val last = archive.byteSize() - END_SIZE
        for (offset in last downTo maxOf(0, last - MAX_COMMENT)) {
            if (int(offset) == END_SIGNATURE && offset + END_SIZE + short(offset + 20) == archive.byteSize()) return offset
        }
        throw MalformedKlibException("Not a zip file: end of central directory is missing")
    }

    private fun findZip64End(end: Long): Long {
        val locator = end - ZIP64_LOCATOR_SIZE
        expect(locator, ZIP64_LOCATOR_SIGNATURE, ZIP64_LOCATOR_SIZE)
        val record = long(locator + 8)
        expect(record, ZIP64_END_SIGNATURE, ZIP64_END_SIZE)
        return record
    }

    private fun expect(offset: Long, signature: Int, size: Int) {
        if (offset < 0 || offset > archive.byteSize() - size) throw MalformedKlibException("Zip record at $offset is out of bounds")
        if (int(offset) != signature) throw MalformedKlibException("Zip record at $offset has an invalid signature")
    }

    private fun short(offset: Long): Int = archive.get(SHORT, offset).toInt() and 0xFFFF

    private fun int(offset: Long): Int = archive.get(INT, offset)

    private fun long(offset: Long): Long = archive.get(LONG, offset)

    private companion object {
        const val END_SIGNATURE = 0x06054B50
        const val END_SIZE = 22
        const val MAX_COMMENT = 0xFFFF
        const val ZIP64_LOCATOR_SIGNATURE = 0x07064B50
        const val ZIP64_LOCATOR_SIZE = 20
        const val ZIP64_END_SIGNATURE = 0x06064B50
        const val ZIP64_END_SIZE = 56
        const val ZIP64_COUNT = 0xFFFFL
        const val ENTRY_SIGNATURE = 0x02014B50
        const val ENTRY_SIZE = 46
        const val LOCAL_SIGNATURE = 0x04034B50
        const val LOCAL_HEADER_SIZE = 30
        const val ENCRYPTED = 1
        const val UNSIGNED_INT = 0xFFFF_FFFFL
        val SHORT: ValueLayout.OfShort = ValueLayout.JAVA_SHORT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN)
        val INT: ValueLayout.OfInt = ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN)
        val LONG: ValueLayout.OfLong = ValueLayout.JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN)
    }
}
