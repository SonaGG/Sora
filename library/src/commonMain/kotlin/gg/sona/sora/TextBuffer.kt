package gg.sona.sora

/**
 * Builds text outside of the managed heap.
 *
 * It grows when needed and keeps its memory after [clear], so one buffer can build the text of every frame. It works in programs
 * without a collector, where `String` templates and `toString` can not be used.
 *
 * ```kotlin
 * TextBuffer().use { text ->
 *     text.append("Score: ")
 *     text.append(score)
 *     text.println()
 * }
 * ```
 *
 * @param capacity The number of bytes to start with.
 */
@Owned
@Send
@Trusted
public class TextBuffer(capacity: Int = 64) : AutoCloseable {
    private var bytes: NativeBuffer<Byte> = bufferOf(maxOf(capacity, SMALLEST))

    /** The number of bytes that the text takes in UTF-8. */
    public var size: Int = 0
        private set

    /** Adds [text]. */
    @Exclusive
    public fun append(text: String) {
        if (hasCollector()) return addAll(text.encodeToByteArray())
        reserve(text.length * MOST_BYTES)
        size += encodeText(text, bytes.address + size)
    }

    /** Adds one character. Half of a surrogate pair becomes a replacement character. */
    @Exclusive
    public fun append(character: Char) {
        val code = if (character.isSurrogate()) REPLACEMENT else character.code
        reserve(MOST_BYTES)
        when {
            code < 0x80 -> add(code)
            code < 0x800 -> {
                add(0xC0 or (code shr 6))
                add(0x80 or (code and 0x3F))
            }
            else -> {
                add(0xE0 or (code shr 12))
                add(0x80 or (code shr 6 and 0x3F))
                add(0x80 or (code and 0x3F))
            }
        }
    }

    /** Adds `true` or `false`. */
    @Exclusive
    public fun append(value: Boolean): Unit = append(if (value) "true" else "false")

    /** Adds the digits of [value]. */
    @Exclusive
    public fun append(value: Int): Unit = append(value.toLong())

    /** Adds the digits of [value]. */
    @Exclusive
    public fun append(value: Long) {
        reserve(LONGEST_NUMBER)
        if (value < 0) add('-'.code)
        var count = 1
        var rest = value / 10
        while (rest != 0L) {
            count++
            rest /= 10
        }
        rest = value
        for (index in size + count - 1 downTo size) {
            val digit = (rest % 10).toInt()
            bytes[index] = ('0'.code + if (digit < 0) -digit else digit).toByte()
            rest /= 10
        }
        size += count
    }

    /** Adds [value] in the form of [Float.toString]. */
    @Exclusive
    public fun append(value: Float) {
        if (hasCollector()) return append(value.toString())
        reserve(LONGEST_NUMBER)
        size += formatFloat(value, bytes.address + size)
    }

    /** Adds [value] in the form of [Double.toString]. */
    @Exclusive
    public fun append(value: Double) {
        if (hasCollector()) return append(value.toString())
        reserve(LONGEST_NUMBER)
        size += formatDouble(value, bytes.address + size)
    }

    /** Removes the text and keeps the memory. */
    @Exclusive
    public fun clear() {
        size = 0
    }

    /** Prints the text and keeps it. */
    public fun print() {
        if (hasCollector()) kotlin.io.print(toString()) else printText(bytes.address, size)
    }

    /** Prints the text and a line break, and removes the text. */
    @Exclusive
    public fun println() {
        append('\n')
        print()
        clear()
    }

    /** Returns the text as a `String`. This needs a collector. */
    override fun toString(): String = ByteArray(size) { bytes[it] }.decodeToString()

    /** Frees the memory. */
    override fun close(): Unit = bytes.close()

    private fun addAll(added: ByteArray) {
        reserve(added.size)
        for (byte in added) add(byte.toInt())
    }

    private fun add(byte: Int) {
        bytes[size++] = byte.toByte()
    }

    private fun reserve(count: Int) {
        if (count > bytes.size - size) grow(count)
    }

    private fun grow(count: Int) {
        val larger = bufferOf(maxOf(bytes.size * 2, size + count))
        for (index in 0..<size) larger[index] = bytes[index]
        bytes.close()
        bytes = larger
    }

    private fun bufferOf(size: Int): NativeBuffer<Byte> = NativeBuffer(size, sizeOfNativeElement<Byte>())

    private companion object {
        const val SMALLEST = 32
        const val MOST_BYTES = 3
        const val LONGEST_NUMBER = 32
        const val REPLACEMENT = 0xFFFD
    }
}
