package suites

import kotlin.test.BeforeTest
import kotlin.test.Test

class Derived : Base() {
    override val name = "derived"

    @Test
    fun zebra() = println("> zebra")

    override fun replaced() = println("> replaced in derived")

    override fun required() = println("> required")

    override fun release() = println("> release derived first")

    @BeforeTest
    fun arrange() = println("> arrange")

    @Test
    fun apple() = println("> apple")
}
