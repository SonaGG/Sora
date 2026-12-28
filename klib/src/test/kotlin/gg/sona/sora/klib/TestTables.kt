package gg.sona.sora.klib

internal object TestTables {
    fun sized(elements: List<ByteArray>, packed: Boolean): ByteArray = WireWriter.message {
        bigEndian(if (packed) -elements.size else elements.size)
        for (element in elements) if (packed) varint(element.size.toLong()) else bigEndian(element.size)
        for (element in elements) raw(element)
    }

    fun declarations(elements: Map<Int, ByteArray>): ByteArray = WireWriter.message {
        bigEndian(elements.size)
        var offset = 4 + 12 * elements.size
        for ((id, bytes) in elements) {
            bigEndian(id).bigEndian(offset).bigEndian(bytes.size)
            offset += bytes.size
        }
        for (bytes in elements.values) raw(bytes)
    }
}
