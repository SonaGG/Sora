package gg.sona.sora.link

import java.nio.ByteBuffer

internal class ObjectArchive private constructor(private val alignment: Int, private val nameSize: Int) {
    fun of(objects: List<ByteArray>): ByteBuffer {
        val archive = ByteBuffer.allocate(MAGIC.length + objects.sumOf { HEADER_SIZE + nameSize + aligned(it.size) })
        archive.put(MAGIC.encodeToByteArray())
        objects.forEachIndexed { index, content ->
            val name = if (nameSize == 0) "$index.o/" else "#1/$nameSize"
            val size = if (nameSize == 0) content.size else nameSize + aligned(content.size)
            val header = name.padEnd(16) + "0".padEnd(12) + "0".padEnd(6) + "0".padEnd(6) + "644".padEnd(8) + "$size".padEnd(10) + HEADER_END
            archive.put(header.encodeToByteArray())
            if (nameSize != 0) archive.put("$index.o".encodeToByteArray().copyOf(nameSize))
            archive.put(content).put(ByteArray(aligned(content.size) - content.size) { '\n'.code.toByte() })
        }
        return archive.flip()
    }

    private fun aligned(size: Int): Int = (size + alignment - 1) / alignment * alignment

    companion object {
        private const val MAGIC = "!<arch>\n"
        private const val HEADER_SIZE = 60
        private const val HEADER_END = "`\n"

        val common = ObjectArchive(alignment = 2, nameSize = 0)
        val apple = ObjectArchive(alignment = 8, nameSize = 12)
    }
}
