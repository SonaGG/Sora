package suites

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Ignore
import kotlin.test.Test

abstract class Base {
    abstract val name: String

    @BeforeTest
    fun prepare() = println("> prepare $name")

    @AfterTest
    open fun release() = println("> release $name")

    @Test
    fun shared() = println("> shared $name")

    @Test
    open fun replaced() = println("> replaced in base")

    @Test
    @Ignore
    fun postponed() = println("> postponed ran")

    @Test
    abstract fun required()
}
