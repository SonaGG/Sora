package gg.sona.sora.klib

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class StringDecoderTest {
    @Test
    fun decodesUtf8() {
        for (text in listOf("", "kotlin", "\u0000\u007F", "\u0080\u07FF", "\u0800\uFFFF", "a\uD83D\uDE00b", "\uDBFF\uDFFF")) {
            assertEquals(text, StringDecoder.decode(text.encodeToByteArray()))
        }
    }

    @Test
    fun decodesUnpairedSurrogates() {
        assertEquals("\uD83D", StringDecoder.decode(bytes(0xED, 0xA0, 0xBD)))
        assertEquals("\uDE00x", StringDecoder.decode(bytes(0xED, 0xB8, 0x80, 0x78)))
    }

    @Test
    fun rejectsInvalidSequences() {
        val invalid = listOf(
            bytes(0x80), bytes(0xC3), bytes(0xC3, 0x28), bytes(0xE2, 0x82), bytes(0xF0, 0x9F, 0x98),
            bytes(0xC0, 0x80), bytes(0xE0, 0x80, 0x80), bytes(0xF0, 0x80, 0x80, 0x80), bytes(0xF4, 0x90, 0x80, 0x80), bytes(0xFF),
        )
        for (sequence in invalid) assertFailsWith<MalformedKlibException> { StringDecoder.decode(sequence) }
    }

    private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }
}
