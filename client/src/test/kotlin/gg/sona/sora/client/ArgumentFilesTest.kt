package gg.sona.sora.client

import kotlin.test.Test
import kotlin.test.assertEquals

class ArgumentFilesTest {
    @Test
    fun readsQuotedAndEscapedArguments() {
        val text = "\"-output\"\n\"C:\\\\my files\\\\app.exe\"\n-opt 'single quoted' \"a\\\"b\" \"\""
        assertEquals(listOf("-output", "C:\\my files\\app.exe", "-opt", "single quoted", "a\"b", ""), ArgumentFiles.parse(text))
    }
}
