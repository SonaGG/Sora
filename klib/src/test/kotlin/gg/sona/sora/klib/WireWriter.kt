package gg.sona.sora.klib

import java.io.ByteArrayOutputStream
import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout

internal class WireWriter {
    private val output = ByteArrayOutputStream()

    fun bytes(): ByteArray = output.toByteArray()

    fun raw(bytes: ByteArray) = apply { output.writeBytes(bytes) }

    fun varint(value: Long) = apply {
        var rest = value
        while (rest and 0x7FL.inv() != 0L) {
            output.write((rest.toInt() and 0x7F) or 0x80)
            rest = rest ushr 7
        }
        output.write(rest.toInt())
    }

    fun field(number: Int, value: Long) = tag(number, WireType.VARINT).varint(value)

    fun field(number: Int, payload: ByteArray) =
        tag(number, WireType.LENGTH_DELIMITED).varint(payload.size.toLong()).raw(payload)

    fun field(number: Int, define: WireWriter.() -> Unit) = field(number, WireWriter().apply(define).bytes())

    fun packed(number: Int, vararg values: Long) = field(number) { for (value in values) varint(value) }

    fun fixed32(number: Int, value: Int) = tag(number, WireType.FIXED32).littleEndian(value.toLong(), Int.SIZE_BYTES)

    fun fixed64(number: Int, value: Long) = tag(number, WireType.FIXED64).littleEndian(value, Long.SIZE_BYTES)

    fun tag(number: Int, wire: Int) = varint((number.toLong() shl 3) or wire.toLong())

    fun bigEndian(value: Int) = apply { for (shift in 24 downTo 0 step 8) output.write(value ushr shift) }

    private fun littleEndian(value: Long, size: Int) = apply { repeat(size) { output.write((value ushr (it * 8)).toInt()) } }

    companion object {
        fun message(define: WireWriter.() -> Unit): ByteArray = WireWriter().apply(define).bytes()

        fun coordinates(start: Int, length: Int): Long {
            var code = 0L
            for (bit in 0..<Int.SIZE_BITS) {
                code = code or ((start ushr bit and 1).toLong() shl (2 * bit))
                code = code or ((length ushr bit and 1).toLong() shl (2 * bit + 1))
            }
            return code
        }

        fun localCoordinates(start: Int, length: Int): Long = coordinates((start shl 1) xor (start shr 31), length)

        fun symbol(kind: SymbolKind, signature: Int): Long = (signature.toLong() shl 8) or kind.ordinal.toLong()

        fun segment(bytes: ByteArray): MemorySegment = Arena.ofAuto().allocateFrom(ValueLayout.JAVA_BYTE, *bytes)
    }
}
