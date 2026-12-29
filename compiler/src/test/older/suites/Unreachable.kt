package suites

import kotlin.test.Test

class Unreachable(private val size: Int) {
    @Test
    fun sized() = println("> sized $size")

    inner class Part {
        @Test
        fun part() = println("> part $size")
    }
}
