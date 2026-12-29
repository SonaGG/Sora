package gg.sona.sora.compiler

import gg.sona.sora.codegen.Target
import gg.sona.sora.klib.Klib
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertEquals

class RuntimeCoverageTest {
    private val requested: Set<String> by lazy {
        val ir = checkNotNull(Klib.load(Path.of(System.getProperty("sora.test.stdlib"))).ir)
        (0..<ir.fileCount).map(ir::file).flatMapTo(sortedSetOf()) { file -> (0..<file.stringCount).map(file::string).filter(NAME::matches) }
    }
    private val absent: List<String> =
        checkNotNull(RuntimeCoverageTest::class.java.getResource("/absent-functions.txt")).readText().trimEnd().lines()

    @Test
    fun everyFunctionOfTheStandardLibraryIsKnown() {
        for (target in listOf(Target.WINDOWS_X64, Target.LINUX_X64)) {
            val library = Path.of(System.getProperty("sora.runtime.dir"), target.directory, "libsora.a").readText(Charsets.ISO_8859_1)
            val defined = NAME.findAll(library).mapTo(HashSet()) { it.value }
            assertEquals(absent, requested.filter { it !in defined })
        }
    }

    private companion object {
        val NAME = Regex("""(Kotlin|Konan)_\w+""")
    }
}
