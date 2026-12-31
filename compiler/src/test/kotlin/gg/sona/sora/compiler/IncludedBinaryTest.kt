package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.link.ProgramHost
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals

class IncludedBinaryTest : ProgramTest(ProgramHost.current) {
    @Test
    fun programsCallIncludedBinaries() {
        for (extension in listOf("o", "a", "bc")) for (level in listOf(OptimizationLevel.RELEASE, OptimizationLevel.DEBUG)) {
            val binary = Path.of(System.getProperty("sora.test.interop"), host.target.klibName, "bundled.$extension")
            val program = host.executable(directory, "bundled-$extension-$level")
            compiler.compile(klibs, "including/main", program, host.target, level, binaries = listOf(binary))
            val (code, output) = host.run(program)
            assertEquals(0 to lines(listOf("42")), code to output, "$extension, $level")
        }
    }
}
