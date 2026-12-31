package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.Target
import gg.sona.sora.link.ProgramHost
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteExisting
import kotlin.io.path.getLastModifiedTime
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.readBytes
import kotlin.io.path.setLastModifiedTime
import kotlin.io.path.writeBytes
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IncrementalBuildTest {
    @TempDir
    lateinit var directory: Path

    private val store: Path get() = directory.resolve("cache")
    private val uncached = Compiler.fromSystemProperties()
    private val caches = ArrayList<ObjectCache>()

    @AfterEach
    fun finishCaches() = caches.forEach(ObjectCache::finish)

    @Test
    fun cachedBuildsMatchCleanBuilds() {
        for (target in TARGETS) for (level in LEVELS) for (debuggable in listOf(false, true)) {
            val cache = open(store)
            val compiler = Compiler.fromSystemProperties(cache)
            build(compiler, "original", target, level, debuggable)
            for (edit in EDITS) {
                val clean = build(uncached, edit, target, level, debuggable).first.readBytes()
                assertContentEquals(clean, build(compiler, edit, target, level, debuggable).first.readBytes(), "$target, $level, $edit, filling")
                cache.finish()
                val (restored, report) = build(Compiler.fromSystemProperties(open(store)), edit, target, level, debuggable)
                assertContentEquals(clean, restored.readBytes(), "$target, $level, $edit, restored")
                assertEquals(emptySet(), report.compiledUnits)
            }
        }
    }

    @Test
    fun largeProgramsAreDeterministic() {
        val klibs = listOf(Path.of(System.getProperty("sora.test.programs"), Target.host.klibName, "programs.klib"), STANDARD_LIBRARY)
        for (level in LEVELS) for (program in listOf("coroutines", "inheritance", "traces")) {
            val compilers = listOf(uncached, uncached, Compiler.fromSystemProperties(open(store)), Compiler.fromSystemProperties())
            val contents = compilers.map { compiler ->
                val output = directory.resolve("$program.exe")
                compiler.compile(klibs, "$program/main", output, Target.host, level)
                output.readBytes()
            }
            contents.drop(1).forEach { assertContentEquals(contents.first(), it, "$program, $level") }
        }
    }

    @Test
    fun editsRebuildOnlyTheirUnits() {
        for (target in TARGETS) {
            val compiler = Compiler.fromSystemProperties(open(directory.resolve("cache-$target")))
            val all = build(compiler, "original", target).second.compiledUnits
            assertContains(all, "$UNIT/Main.kt")
            assertEquals(setOf("$UNIT/Numbers.kt"), build(compiler, "body", target).second.compiledUnits)
            val text = build(compiler, "text", target).second.compiledUnits
            assertContains(text, "$UNIT/Labels.kt")
            assertTrue(text.all { it == "$UNIT/Labels.kt" || it.startsWith("~data:") }, "$text")
            val addition = build(compiler, "addition", target).second.compiledUnits
            assertContains(addition, "$UNIT/Labels.kt")
            assertFalse(addition.any { it.startsWith(UNIT) && it != "$UNIT/Labels.kt" }, "$addition")
        }
    }

    @Test
    fun releaseEditsRebuildTheProgramAndItsCallers() {
        for (target in TARGETS) {
            val cache = open(directory.resolve("cache-$target"))
            val compiler = divided(cache)
            val all = build(compiler, "original", target, OptimizationLevel.RELEASE).second.compiledUnits
            assertTrue(all.size > 40, "${all.size}")
            for (edit in EDITS) {
                val rebuilt = build(compiler, edit, target, OptimizationLevel.RELEASE).second.compiledUnits
                assertTrue(rebuilt.any { it.startsWith(UNIT) } && rebuilt.size <= RELEASE_LIMITS.getValue(edit), "$target, $edit, $rebuilt")
            }
            cache.finish()
        }
    }

    @Test
    fun dividedReleaseBuildsMatchCleanBuilds() {
        for (target in TARGETS) {
            val clean = divided()
            val cache = open(store)
            val compiler = divided(cache)
            for (edit in listOf("original") + EDITS) {
                val expected = build(clean, edit, target, OptimizationLevel.RELEASE).first.readBytes()
                assertContentEquals(expected, build(compiler, edit, target, OptimizationLevel.RELEASE).first.readBytes(), "$target, $edit")
            }
            cache.finish()
        }
    }

    @Test
    fun optionsAreNotShared() {
        val compiler = Compiler.fromSystemProperties(open(store))
        val all = build(compiler, "original").second.compiledUnits
        assertEquals(all, build(compiler, "original", debuggable = true).second.compiledUnits)
        assertEquals(emptySet(), build(compiler, "original").second.compiledUnits)
    }

    @Test
    fun restoredProgramsCanRun() {
        val cache = open(store)
        val compiler = Compiler.fromSystemProperties(cache)
        val output = build(compiler, "original").first
        cache.finish()
        output.deleteExisting()
        assertTrue(Files.isExecutable(build(compiler, "original").first))
    }

    @Test
    fun unchangedBuildsKeepTheExecutable() {
        val cache = open(store)
        val compiler = Compiler.fromSystemProperties(cache)
        val output = build(compiler, "original").first
        cache.finish()
        val written = FileTime.fromMillis(1_000_000_000_000)
        output.setLastModifiedTime(written)
        build(compiler, "original")
        assertEquals(written, output.getLastModifiedTime())
    }

    @Test
    fun editedProgramsRunAndTraceAcrossUnits() {
        val cache = open(store)
        val compiler = Compiler.fromSystemProperties(cache)
        val expected = mapOf("original" to listOf("12", "first label"), "body" to listOf("30", "first label"), "text" to listOf("12", "second label"), "addition" to listOf("12", "<added label>"))
        for ((edit, lines) in expected) {
            val output = ProgramHost.current.run(build(compiler, edit).first).output.lines().map(String::trimEnd)
            assertEquals(lines, output.take(2), edit)
            assertContains(output[2], "stopped")
            val frames = output.filter { it.trimStart().startsWith("at edits.") }.map { it.substringAfterLast('(') }
            assertEquals(listOf("Failures.kt:4)", "Failures.kt:5)", "Failures.kt:5)", "Main.kt:7)"), frames, "$output")
        }
        cache.finish()
    }

    @Test
    fun damagedEntriesAreRebuilt() {
        val cache = open(store)
        val (output, first) = build(Compiler.fromSystemProperties(cache), "original")
        val clean = output.readBytes()
        cache.finish()
        val damages = listOf<(ByteArray) -> ByteArray>(
            { it.copyOf().also { bytes -> bytes[bytes.lastIndex] = (bytes.last() + 1).toByte() } },
            { it.copyOf(it.size / 2) },
            { ByteArray(0) },
        )
        for (damage in damages) {
            entries().forEach { it.writeBytes(damage(it.readBytes())) }
            val repairing = open(store)
            val (rebuilt, report) = build(Compiler.fromSystemProperties(repairing), "original")
            repairing.finish()
            assertContentEquals(clean, rebuilt.readBytes())
            assertEquals(first.compiledUnits, report.compiledUnits)
        }
    }

    @Test
    fun simultaneousBuildsShareTheCache() {
        val original = build(uncached, "original").first
        val clean = original.readBytes()
        val compilers = List(2) { Compiler.fromSystemProperties(open(store)) }
        Executors.newFixedThreadPool(6).use { threads ->
            val builds = List(6) { index ->
                Callable {
                    val output = directory.resolve("parallel-$index").createDirectories().resolve(original.fileName)
                    compilers[index % 2].compile(klibs("original", Target.host), "edits/main", output, Target.host, OptimizationLevel.DEBUG)
                    output.readBytes()
                }
            }
            threads.invokeAll(builds).forEach { assertContentEquals(clean, it.get()) }
        }
    }

    @Test
    fun theOldestEntriesAreRemovedFirst() {
        val content = ByteArray(1000)
        val cache = open(store)
        for (key in listOf("aa1", "bb2", "cc3")) cache.store(key, content)
        cache.finish()
        entries().sorted().forEachIndexed { index, file -> file.setLastModifiedTime(FileTime.fromMillis(1_000_000L * (index + 1))) }
        assertTrue(open(store).find("aa1") != null)
        val limited = ObjectCache(store, limit = 3500)
        limited.store("dd4", content)
        limited.finish()
        assertEquals(listOf("aa1", "cc3", "dd4"), entries().map { it.fileName.toString() }.sorted())
    }

    private fun divided(cache: ObjectCache? = null) = Compiler.fromSystemProperties(cache, smallestSplit = 0, largestUnit = 150)

    private fun open(directory: Path): ObjectCache = ObjectCache(directory).also(caches::add)

    private fun entries(): List<Path> = Files.walk(store).use { files -> files.filter { it.isRegularFile() }.toList() }

    private fun klibs(edit: String, target: Target): List<Path> =
        listOf(Path.of(System.getProperty("sora.test.edits"), target.klibName, edit, "programs.klib"), STANDARD_LIBRARY)

    private fun build(
        compiler: Compiler,
        edit: String,
        target: Target = Target.host,
        level: OptimizationLevel = OptimizationLevel.DEBUG,
        debuggable: Boolean = false,
    ): Pair<Path, BuildReport> {
        val output = directory.resolve("$edit-$target-$level${target.extension}")
        return output to compiler.compile(klibs(edit, target), "edits/main", output, target, level, debuggable = debuggable)
    }

    private companion object {
        const val UNIT = "programs/edits"
        val EDITS = listOf("body", "text", "addition")
        val RELEASE_LIMITS = mapOf("body" to 2, "text" to 2, "addition" to 5)
        val TARGETS = Target.entries.filter { Path.of(System.getProperty("sora.test.edits"), it.klibName).isDirectory() }.distinctBy(Target::klibName)
        val LEVELS = listOf(OptimizationLevel.DEBUG, OptimizationLevel.RELEASE)
        val STANDARD_LIBRARY: Path = Path.of(System.getProperty("sora.test.stdlib"))
    }
}
