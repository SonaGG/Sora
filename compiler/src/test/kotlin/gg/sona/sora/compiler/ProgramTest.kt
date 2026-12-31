package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.link.ProgramHost
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.io.CleanupMode
import org.junit.jupiter.api.io.TempDir
import java.net.URL
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.test.assertEquals

abstract class ProgramTest(protected val host: ProgramHost) {
    @TempDir(cleanup = CleanupMode.NEVER)
    lateinit var directory: Path

    protected val compiler = Compiler.fromSystemProperties()
    protected open val extras = listOf("older.klib", "library.klib", "tuples.klib", "setup.klib")
    private val splitting = Compiler.fromSystemProperties(smallestSplit = 0)
    private val platform = Path.of(System.getProperty("sora.test.platform"), host.target.klibName)
    protected val klibs by lazy {
        val klibName = host.target.klibName
        (extras + "programs.klib").map { Path.of(System.getProperty("sora.test.programs"), klibName, it) }.filter(Path::exists) +
            listOf(Path.of(System.getProperty("sora.test.stdlib"))) +
            INTEROP.map { Path.of(System.getProperty("sora.test.interop"), klibName, it) } +
            platform.listDirectoryEntries()
    }

    @BeforeEach
    fun requireHost() {
        assumeTrue(host.isAvailable, "${host.target} programs can not run on this machine")
        assumeTrue(platform.exists(), "This version of Kotlin has no libraries for ${host.target}")
    }

    @AfterEach
    fun discardPrograms() = host.discard(directory)

    protected fun checkRecorded(name: String, collections: List<Boolean> = NORMAL + true, levels: List<OptimizationLevel> = OptimizationLevel.entries) =
        check(name, *recorded(name).toTypedArray(), collections = collections, levels = levels)

    protected fun recorded(name: String): List<String> {
        val resource = resource("$name-${System.getProperty("sora.test.language")}") ?: checkNotNull(resource(name))
        return resource.readText().trimEnd().lines()
    }

    private fun resource(name: String): URL? = ProgramTest::class.java.getResource("/$name.txt")

    protected fun check(name: String, vararg lines: String, collections: List<Boolean> = NORMAL + true, levels: List<OptimizationLevel> = OptimizationLevel.entries) {
        for (level in levels) {
            for (collectsAlways in collections) {
                val (code, output) = host.run(compile("$name/main", level, collectsAlways))
                assertEquals(0, code, "$level, $collectsAlways: $output")
                assertEquals(lines(lines.asList()), output, "$level, $collectsAlways")
            }
        }
        val (code, output) = host.run(compile("$name/main", OptimizationLevel.RELEASE, compiler = splitting))
        assertEquals(0, code, "split: $output")
        assertEquals(lines(lines.asList()), output, "split")
    }

    protected fun compile(entry: String, level: OptimizationLevel, collectsAlways: Boolean = false, compiler: Compiler = this.compiler, collects: Boolean = true, libraries: List<Path> = klibs): Path {
        val executable = host.executable(directory, "${entry.replace('/', '-')}-$level")
        compiler.compile(libraries, entry, executable, host.target, level, collectsAlways, debuggable = level == OptimizationLevel.DEBUG, collects = collects)
        return executable
    }

    protected fun lines(texts: List<String>): String = texts.joinToString("") { "$it\r\n" }.replace("\r\n", host.lineEnding)

    protected companion object {
        val NORMAL = listOf(false)
        private val INTEROP = listOf("shapes.klib", "distant.klib", "carrier.klib", "compiled.klib", "bundled.klib")
    }
}
