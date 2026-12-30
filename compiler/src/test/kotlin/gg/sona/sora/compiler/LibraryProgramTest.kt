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
    fun closing() {
        checkRecorded("closing")
        for (level in listOf(OptimizationLevel.RELEASE, OptimizationLevel.SIZE)) {
            for (collects in listOf(true, false)) {
                val (code, output) = host.run(compile("closing.manual/main", level, collects = collects))
                assertEquals(0 to lines(recorded("closing-manual")), code to output)
            }
        }
    }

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
    fun ownedlist() {
        checkRecorded("ownedlist")
        for (level in listOf(OptimizationLevel.RELEASE, OptimizationLevel.AGGRESSIVE, OptimizationLevel.SIZE)) {
            for (collects in listOf(true, false)) {
                val (code, output) = host.run(compile("ownedlist.manual/main", level, collects = collects))
                assertEquals(0 to lines(recorded("ownedlist-manual")), code to output)
            }
        }
    }

    @Test
    fun compound() = checkRecorded("compound")
}
