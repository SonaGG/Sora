package gg.sona.sora.compiler

import gg.sona.sora.codegen.Target
import gg.sona.sora.klib.Klib
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RuntimeCoverageTest {
    private val requested: Set<String> by lazy {
        val ir = checkNotNull(Klib.load(Path.of(System.getProperty("sora.test.stdlib"))).ir)
        (0..<ir.fileCount).map(ir::file).flatMapTo(sortedSetOf()) { file -> (0..<file.stringCount).map(file::string).filter(NAME::matches) }
    }
    private val absent: List<String> =
        checkNotNull(RuntimeCoverageTest::class.java.getResource("/absent-functions.txt")).readText().trimEnd().lines()

    @Test
    fun everyFunctionOfTheStandardLibraryIsKnown() {
        val libraries = Target.entries.map { Path.of(System.getProperty("sora.runtime.dir"), it.directory, "libsora.a") }.filter(Path::exists)
        assertTrue(libraries.isNotEmpty())
        for (path in libraries) {
            val library = path.readText(Charsets.ISO_8859_1)
            val defined = NAME.findAll(library).mapTo(HashSet()) { it.value }
            val missing = requested.filter { it !in defined }
            assertEquals(if ("macos" in path.parent.name) absent.filter { it in missing } else absent, missing)
        }
    }

    private companion object {
        val NAME = Regex("""(Kotlin|Konan)_\w+""")
    }
}
