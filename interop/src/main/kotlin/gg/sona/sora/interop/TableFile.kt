package gg.sona.sora.interop

import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.TRUNCATE_EXISTING
import java.nio.file.StandardOpenOption.WRITE

internal object TableFile {
    fun write(path: Path, rows: List<MessageWriter>) {
        val header = MessageWriter()
        header.bigEndian(-rows.size)
        for (row in rows) header.varint(row.size.toLong())
        FileChannel.open(path, CREATE, WRITE, TRUNCATE_EXISTING).use { channel ->
            channel.append(header)
            for (row in rows) channel.append(row)
            channel.force(true)
        }
    }

    private fun FileChannel.append(content: MessageWriter) {
        val buffer = ByteBuffer.wrap(content.bytes, 0, content.size)
        while (buffer.hasRemaining()) write(buffer)
    }
}
