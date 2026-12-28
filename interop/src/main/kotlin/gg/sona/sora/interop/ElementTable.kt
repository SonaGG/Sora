package gg.sona.sora.interop

internal class ElementTable {
    val writer = MessageWriter(1024)
    private var ends = IntArray(64)

    var count = 0
        private set

    val start: Int get() = if (count == 0) 0 else ends[count - 1]

    fun start(index: Int): Int = if (index == 0) 0 else ends[index - 1]

    fun end(index: Int): Int = ends[index]

    fun commit(): Int {
        if (count == ends.size) ends = ends.copyOf(count * 2)
        ends[count] = writer.size
        return count++
    }

    fun rollback() = writer.truncate(start)

    fun encode(): MessageWriter {
        val output = MessageWriter(writer.size + count * 2 + 4)
        output.bigEndian(-count)
        for (index in 0..<count) output.varint((end(index) - start(index)).toLong())
        output.raw(writer.bytes, writer.size)
        return output
    }
}
