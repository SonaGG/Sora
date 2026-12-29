package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.link.ProgramHost
import kotlin.test.Test
import kotlin.test.assertEquals

abstract class PosixRuntimeTest(host: ProgramHost, newerCpu: String) : RuntimeTest(host, newerCpu) {
    @Test
    fun threadsCollectWhileTheProgramExits() {
        for (level in OptimizationLevel.entries) {
            val (code, output) = host.run(compile("exits/main", level))
            assertEquals(0, code, output)
            assertEquals(lines(listOf("text 2", "left 999")), output)
            assertEquals(lines(listOf("left 999")), host.run(compile("exits/returns", level)).output)
        }
    }
}
