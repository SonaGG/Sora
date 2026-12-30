package gg.sona.sora

import kotlin.test.Test
import kotlin.test.assertEquals

class TextBufferTest {
    @Test
    fun writesNumbersLikeToString() = TextBuffer(1).use { text ->
        val longs = listOf(0L, 9L, -10L, 1234567890123L, Long.MAX_VALUE, Long.MIN_VALUE)
        val doubles = listOf(0.0, -0.0, 1.5, 1.0E-9, 123456789.0, Double.MAX_VALUE, Double.NaN, Double.NEGATIVE_INFINITY)
        longs.forEach { text.append(it) }
        doubles.forEach { text.append(it) }
        doubles.forEach { text.append(it.toFloat()) }
        text.append(Int.MIN_VALUE)
        text.append(true)
        assertEquals(longs.joinToString("") + doubles.joinToString("") + doubles.joinToString("") { it.toFloat().toString() } + "-2147483648true", text.toString())
    }

    @Test
    fun writesText() = TextBuffer().use { text ->
        text.append("a\u00E9\u20AC\uD83D\uDE00")
        text.append('\u00DF')
        text.append('\u20AC')
        text.append('\uD83D')
        assertEquals("a\u00E9\u20AC\uD83D\uDE00\u00DF\u20AC\uFFFD", text.toString())
        assertEquals(18, text.size)
    }

    @Test
    fun startsAgainAfterClear() = TextBuffer().use { text ->
        repeat(100) { text.append("0123456789") }
        assertEquals(1000, text.size)
        text.clear()
        text.append(7)
        assertEquals("7", text.toString())
    }
}
