package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.link.ProgramHost
import kotlin.test.Test
import kotlin.test.assertEquals

abstract class LibraryProgramTest(host: ProgramHost) : ProgramTest(host) {
    @Test
    fun allocationfree() = checkRecorded("allocationfree", levels = listOf(OptimizationLevel.RELEASE, OptimizationLevel.AGGRESSIVE, OptimizationLevel.SIZE))

    @Test
    fun ownership() = checkRecorded("ownership")

    @Test
    fun sharing() = checkRecorded("sharing")

    @Test
    fun manual() {
        checkRecorded("manual")
        for (level in listOf(OptimizationLevel.RELEASE, OptimizationLevel.AGGRESSIVE, OptimizationLevel.SIZE)) {
            assertEquals(0 to lines(recorded("manual")), host.run(compile("manual/main", level, collects = false)).let { (code, output) -> code to output })
        }
    }

    @Test
    fun compound() = checkRecorded("compound")
}
