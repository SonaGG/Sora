package gg.sona.sora.link

import java.nio.ByteBuffer

internal object ObjectArchive {
    private const val MAGIC = "!<arch>\n"
    private const val HEADER_SIZE = 60
    private const val HEADER_END = "`\n"

    fun of(objects: List<ByteArray>): ByteBuffer {
        val archive = ByteBuffer.allocate(MAGIC.length + objects.sumOf { HEADER_SIZE + it.size + it.size % 2 })
        archive.put(MAGIC.encodeToByteArray())
        objects.forEachIndexed { index, content ->
            val header = "$index.o/".padEnd(16) + "0".padEnd(12) + "0".padEnd(6) + "0".padEnd(6) + "644".padEnd(8) + "${content.size}".padEnd(10) + HEADER_END
            archive.put(header.encodeToByteArray()).put(content)
            if (content.size % 2 != 0) archive.put('\n'.code.toByte())
        }
        return archive.flip()
    }
}
