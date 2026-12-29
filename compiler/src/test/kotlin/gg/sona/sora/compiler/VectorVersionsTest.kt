package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.VectorLevel
import gg.sona.sora.link.ProgramHost
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.io.CleanupMode
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

abstract class VectorVersionsTest(private val host: ProgramHost) {
    @TempDir(cleanup = CleanupMode.NEVER)
    lateinit var directory: Path

    private val compiler = Compiler.fromSystemProperties()
    private val klibs = listOf(
        Path.of(System.getProperty("sora.test.programs"), host.target.klibName, "programs.klib"),
        Path.of(System.getProperty("sora.test.stdlib")),
    )

    @BeforeEach
    fun requireHost() = assumeTrue(host.isAvailable, "${host.target} programs need a WSL distribution that starts")

    @AfterEach
    fun discardPrograms() = host.discard(directory)

    @Test
    fun everyVersionComputesTheSameBits() {
        val expected = output("main", VectorLevel.BASELINE)
        for (vectors in WIDE) {
            for (limit in listOf(null, VectorLevel.BASELINE)) {
                for (stress in listOf(false, true)) assertEquals(expected, output("main", vectors, limit, stress), "$vectors $limit $stress")
            }
        }
    }

    @Test
    fun collectionsFindReferencesOfWideVersions() {
        for (vectors in WIDE) assertEquals("0 4${host.lineEnding}", output("collecting", vectors, stress = true), "$vectors")
    }

    @Test
    fun onlySupportedVersionsRun() {
        for (limit in listOf(null, VectorLevel.AVX)) {
            val executable = compile("main", VectorLevel.AVX2, limit)
            val versions = MachineCode.of(executable).filter { isWide(it.name) }
            assertTrue(versions.size >= 8, "$versions")
            versions.forEach { it.replaceWithTrap(executable) }
            val code = host.run(executable).code
            if (limit == null) assertNotEquals(0, code) else assertEquals(0, code)
        }
    }

    @Test
    fun onlyWideVersionsNeedWideVectors() {
        val functions = MachineCode.of(compile("main", VectorLevel.AVX512)).filter(MachineCode::usesWideVectors).map(MachineCode::name)
        assertTrue(functions.any { ":avx512" in it })
        assertEquals(emptyList(), functions.filterNot { isWide(it) || "WideE" in it })
    }

    private fun isWide(name: String): Boolean = ":avx" in name

    private fun output(entry: String, vectors: VectorLevel, limit: VectorLevel? = null, stress: Boolean = false): String {
        val (code, output) = host.run(compile(entry, vectors, limit, stress))
        assertEquals(0, code, output)
        return output
    }

    private fun compile(entry: String, vectors: VectorLevel, limit: VectorLevel? = null, stress: Boolean = false): Path {
        val executable = host.executable(directory, "$entry-$vectors-$limit-$stress")
        compiler.compile(
            klibs, "vectors/$entry", executable, host.target, OptimizationLevel.RELEASE,
            collectsAlways = stress, debuggable = true, vectors = vectors, processorLimit = limit,
        )
        return executable
    }

    private companion object {
        val WIDE = listOf(VectorLevel.AVX2, VectorLevel.AVX512)
    }
}
