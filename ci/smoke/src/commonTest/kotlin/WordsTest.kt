package smoke

import kotlin.test.Test
import kotlin.test.assertEquals

class WordsTest {
    @Test
    fun countsWords() = assertEquals(mapOf("a" to 2, "b" to 1), words("a b a"))
}
