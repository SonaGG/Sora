package suites

import kotlin.test.AfterTest
import kotlin.test.Test

private var attempts = 0

class Unbuildable {
    init {
        println("> attempt ${++attempts}")
        check(attempts > 5) { "unbuildable" }
    }

    @AfterTest
    fun clean() = println("> cleaned unbuildable")

    @Test
    fun unreachable() = println("> unbuildable ran")
}
