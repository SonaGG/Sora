package suites

import kotlin.test.AfterClass
import kotlin.test.BeforeClass
import kotlin.test.Test

object Single {
    private var count = 0

    @BeforeClass
    fun begin() = println("> begin ${count++}")

    @Test
    fun one() = println("> one ${count++}")

    @Test
    fun two() = println("> two ${count++}")

    @AfterClass
    fun end() = println("> end $count")
}
