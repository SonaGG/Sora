package suites

import kotlin.test.AfterClass
import kotlin.test.AfterTest
import kotlin.test.BeforeClass
import kotlin.test.BeforeTest
import kotlin.test.Ignore
import kotlin.test.Test

class Hooked {
    private val items = ArrayList<Int>()

    init {
        println("> created")
    }

    @BeforeTest
    fun fill() {
        items.add(1)
    }

    @AfterTest
    fun report() = println("> items $items")

    @Test
    fun first() {
        items.add(2)
    }

    @Test
    fun second() {
        items.add(3)
    }

    @Test
    @Ignore
    fun skipped() = println("> skipped ran")

    companion object {
        @BeforeClass
        fun open() = println("> open")

        @AfterClass
        fun close() = println("> close")
    }

    class Nested {
        @Test
        fun inside() = println("> inside")
    }
}
