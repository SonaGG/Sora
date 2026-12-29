package gg.sona.sora.conformance

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IsolationTest {
    @Test
    fun ordinaryTestsShareBatches() {
        assertFalse(needsIsolation("package sample\n\nclass Item\n\n$BOX"))
        assertFalse(needsIsolation("package sample\n\n// \"other.Item\"\nval name = \"a sample\"\n\n$BOX"))
    }

    @Test
    fun testsThatQuoteTheirPackageStandAlone() {
        assertTrue(needsIsolation("package sample\n\nval name = \"sample.Item\"\n\n$BOX"))
        assertTrue(needsIsolation("package sample.nested\n\nval name = \"class sample.nested.Item\"\n\n$BOX"))
    }

    @Test
    fun testsThatSeeInternalsOfSomeModulesStandAlone() {
        assertTrue(needsIsolation(modules("main(first)(second)")))
        assertFalse(needsIsolation(modules("main()(first, second)")))
        assertFalse(needsIsolation(modules("main(first, second)")))
    }

    private fun modules(main: String): String =
        "// MODULE: first\n// FILE: first.kt\nclass First\n// MODULE: second\n// FILE: second.kt\nclass Second\n// MODULE: $main\n// FILE: main.kt\n$BOX"

    private fun needsIsolation(source: String): Boolean =
        TestPreparer().prepare(BoxTestParser().parse("sample", source)).needsIsolation

    private companion object {
        const val BOX = "fun box(): String = \"OK\"\n"
    }
}
