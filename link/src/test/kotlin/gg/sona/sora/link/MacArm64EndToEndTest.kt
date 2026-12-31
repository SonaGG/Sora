package gg.sona.sora.link

import gg.sona.sora.codegen.OptimizationLevel
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class MacArm64EndToEndTest : EndToEndTest(ProgramHost.MACOS_ARM64, largestExecutable = 128 * 1024) {
    @Test
    fun programsWithSymbolsRunWhereTheirSymbolsAre() {
        for (level in OptimizationLevel.entries) {
            val program = link(ThrowProgram(iterations = 200, depth = 10, stress = true).build(), "symbols", level, keepsSymbols = true)
            val (code, output) = host.run(program)
            assertEquals(0, code, "$level: $output")
            assertEquals(200L * 199, output.lines().first().toLong(), "$level")
            assertEquals(0, call("codesign", "--verify", "--strict", program.toString()).first, "$level")
            for (file in listOf(program, host.debugFile(program))) assertContains(call("nm", file.toString()).second, HIGH_MAIN, "$level: $file")
        }
    }

    private fun call(vararg command: String): Pair<Int, String> {
        val process = ProcessBuilder(*command).redirectErrorStream(true).start()
        val output = process.inputReader().use { it.readText() }
        return process.waitFor() to output
    }

    private companion object {
        val HIGH_MAIN = Regex("(?m)^00000100[0-9a-f]{8} [Tt] _main$")
    }
}
