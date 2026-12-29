package suites

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class Broken {
    @BeforeTest
    fun fail(): Unit = throw IllegalStateException("broken hook")

    @AfterTest
    fun clean() = println("> cleaned")

    @Test
    fun unreachable() = println("> unreachable ran")
}
